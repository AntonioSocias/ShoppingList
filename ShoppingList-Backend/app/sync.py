from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException, Response
from sqlalchemy import func, select, update
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy.orm import Session

from app.database import get_db
from app.models import ListState, ProcessedOperation, Product
from app.products import database_error, parse_product_id, snapshot
from app.schemas import SyncAck, SyncRequest, SyncResponse

router = APIRouter(prefix="/api/v1", tags=["sync"])


@router.post("/sync", response_model=SyncResponse)
def sync_operation(body: SyncRequest, response: Response, db: Session = Depends(get_db)):
    operation_id = UUID(body.operation_id)
    product_id = parse_product_id(body.product_id)
    try:
        with db.begin():
            # Same singleton lock as PATCH: serialize all writes and duplicate checks.
            state = db.execute(
                select(ListState).where(ListState.id == 1).with_for_update()
            ).scalar_one_or_none()
            if state is None:
                raise HTTPException(status_code=503, detail="List not initialized")

            previous = db.get(ProcessedOperation, operation_id)
            if previous is not None:
                if previous.product_id != product_id or previous.purchased != body.purchased:
                    raise HTTPException(status_code=409, detail="Operation ID reused with different content")
                applied_version = previous.applied_version
            else:
                product = db.get(Product, product_id)
                if product is None:
                    raise HTTPException(status_code=404, detail="Product not found")
                applied_version = state.version
                if product.purchased != body.purchased:
                    db.execute(
                        update(Product).where(Product.id == product_id)
                        .values(purchased=body.purchased, updated_at=func.now())
                    )
                    applied_version = db.execute(
                        update(ListState).where(ListState.id == 1)
                        .values(version=ListState.version + 1, updated_at=func.now())
                        .returning(ListState.version)
                    ).scalar_one()
                db.add(ProcessedOperation(
                    operation_id=operation_id, product_id=product_id,
                    purchased=body.purchased, applied_version=applied_version,
                ))
                db.flush()
            current = snapshot(db)
            if applied_version > int(current.version):
                raise HTTPException(status_code=500, detail="Inconsistent operation history")
            result = SyncResponse(
                ack=SyncAck(operation_id=body.operation_id, applied_version=str(applied_version)),
                snapshot=current,
            )
        # No acknowledgement before successful commit.
    except SQLAlchemyError as exc:
        raise database_error(exc) from exc
    response.headers["Cache-Control"] = "no-store"
    return result
