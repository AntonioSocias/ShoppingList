from fastapi import FastAPI, HTTPException
from sqlalchemy import text
from sqlalchemy.exc import SQLAlchemyError

from app.database import engine
from app.products import router as products_router
from app.sync import router as sync_router


app = FastAPI(
    title="ShoppingList API",
    description="Backend para listas de la compra compartidas",
    version="0.1.0"
)


app.include_router(products_router)
app.include_router(sync_router)


@app.get("/")
def root():
    return {
        "app": "ShoppingList",
        "version": "0.1.0",
        "status": "running"
    }


@app.get("/health")
def health():
    try:
        with engine.connect() as connection:
            connection.execute(text("SELECT 1"))

        return {
            "api": "online",
            "database": "connected"
        }

    except SQLAlchemyError:
        raise HTTPException(
            status_code=503,
            detail="Database unavailable"
        )
