from datetime import datetime
from uuid import UUID

from sqlalchemy import BigInteger, Boolean, CheckConstraint, DateTime, Identity, SmallInteger, Text, Uuid, false, func, text
from sqlalchemy.orm import Mapped, mapped_column

from app.database import Base


class Product(Base):
    __tablename__ = "products"
    __table_args__ = (CheckConstraint("btrim(name) <> ''", name="ck_products_name_nonempty"),)

    id: Mapped[int] = mapped_column(BigInteger, Identity(always=True), primary_key=True)
    name: Mapped[str] = mapped_column(Text, nullable=False)
    purchased: Mapped[bool] = mapped_column(Boolean, nullable=False, server_default=false())
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, server_default=func.now())


class ListState(Base):
    __tablename__ = "list_state"
    __table_args__ = (
        CheckConstraint("id = 1", name="ck_list_state_singleton"),
        CheckConstraint("version >= 1", name="ck_list_state_version"),
    )

    id: Mapped[int] = mapped_column(SmallInteger, primary_key=True, autoincrement=False)
    version: Mapped[int] = mapped_column(BigInteger, nullable=False, server_default=text("1"))
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, server_default=func.now())


class ProcessedOperation(Base):
    __tablename__ = "processed_operations"
    __table_args__ = (
        CheckConstraint("product_id >= 1", name="ck_processed_product_positive"),
        CheckConstraint("applied_version >= 1", name="ck_processed_version_positive"),
    )

    operation_id: Mapped[UUID] = mapped_column(Uuid(as_uuid=True), primary_key=True)
    product_id: Mapped[int] = mapped_column(BigInteger, nullable=False)
    purchased: Mapped[bool] = mapped_column(Boolean, nullable=False)
    applied_version: Mapped[int] = mapped_column(BigInteger, nullable=False)
    processed_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, server_default=func.now())
