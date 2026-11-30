import logging
import re

from fastapi import APIRouter, Depends, HTTPException, Response
from sqlalchemy import func, select, true, update
from sqlalchemy.exc import OperationalError, SQLAlchemyError
from sqlalchemy.orm import Session

from app.database import get_db
from app.models import ListState, Product
from app.schemas import ProductResponse, ProductUpdate, SnapshotResponse

router = APIRouter(prefix="/api/v1/products", tags=["products"])
logger = logging.getLogger(__name__)
MAX_BIGINT = 9223372036854775807


def parse_product_id(value: str) -> int:
    if not re.fullmatch(r"[1-9][0-9]{0,18}", value):
        raise HTTPException(status_code=422, detail="Invalid product ID")
    number = int(value)
    if number > MAX_BIGINT:
        raise HTTPException(status_code=422, detail="Invalid product ID")
    return number


def snapshot(db: Session) -> SnapshotResponse:
    # One SQL statement gives a consistent PostgreSQL statement snapshot.
    statement = (
        select(ListState.version, Product.id, Product.name, Product.purchased)
        .select_from(ListState)
        .outerjoin(Product, true())
        .where(ListState.id == 1)
        .order_by(Product.id.asc())
    )
    rows = db.execute(statement).all()
    if not rows:
        raise HTTPException(status_code=503, detail="List not initialized")
    return SnapshotResponse(
        version=str(rows[0].version),
        products=[
            ProductResponse(id=str(row.id), name=row.name, purchased=row.purchased)
            for row in rows if row.id is not None
        ],
    )


def database_error(exc: SQLAlchemyError) -> HTTPException:
    logger.error("Product database request failed (%s)", type(exc).__name__)
    if isinstance(exc, OperationalError) or getattr(exc, "connection_invalidated", False):
        return HTTPException(status_code=503, detail="Database unavailable")
    return HTTPException(status_code=500, detail="Database request failed")


@router.get("", response_model=SnapshotResponse)
def get_products(response: Response, db: Session = Depends(get_db)):
    try:
        with db.begin():
            result = snapshot(db)
    except SQLAlchemyError as exc:
        raise database_error(exc) from exc
    response.headers["Cache-Control"] = "no-store"
    return result


@router.patch("/{id}", response_model=SnapshotResponse)
def patch_product(id: str, body: ProductUpdate, response: Response, db: Session = Depends(get_db)):
    product_id = parse_product_id(id)
    try:
        with db.begin():
            state = db.execute(
                select(ListState).where(ListState.id == 1).with_for_update()
            ).scalar_one_or_none()
            if state is None:
                raise HTTPException(status_code=503, detail="List not initialized")
            product = db.get(Product, product_id)
            if product is None:
                raise HTTPException(status_code=404, detail="Product not found")
            if product.purchased != body.purchased:
                db.execute(
                    update(Product).where(Product.id == product_id)
                    .values(purchased=body.purchased, updated_at=func.now())
                )
                db.execute(
                    update(ListState).where(ListState.id == 1)
                    .values(version=ListState.version + 1, updated_at=func.now())
                )
            result = snapshot(db)
    except SQLAlchemyError as exc:
        raise database_error(exc) from exc
    response.headers["Cache-Control"] = "no-store"
    return result
