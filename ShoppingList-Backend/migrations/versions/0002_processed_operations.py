"""Persist operation acknowledgements for offline retries."""
from alembic import op
import sqlalchemy as sa

revision = "0002_processed_operations"
down_revision = "0001_initial_catalog"
branch_labels = None
depends_on = None


def upgrade():
    op.create_table(
        "processed_operations",
        sa.Column("operation_id", sa.Uuid(as_uuid=True), primary_key=True),
        sa.Column("product_id", sa.BigInteger(), nullable=False),
        sa.Column("purchased", sa.Boolean(), nullable=False),
        sa.Column("applied_version", sa.BigInteger(), nullable=False),
        sa.Column("processed_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.func.now()),
        sa.CheckConstraint("product_id >= 1", name="ck_processed_product_positive"),
        sa.CheckConstraint("applied_version >= 1", name="ck_processed_version_positive"),
    )


def downgrade():
    # Destructive to retry history. Never downgrade while clients can retry.
    op.drop_table("processed_operations")
