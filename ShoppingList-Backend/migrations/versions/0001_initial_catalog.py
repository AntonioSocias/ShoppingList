"""Create and seed the single shared catalog."""
from alembic import op
import sqlalchemy as sa

revision = "0001_initial_catalog"
down_revision = None
branch_labels = None
depends_on = None

NAMES = (
    "Leche", "Pan", "Huevos", "Arroz", "Pasta",
    "Tomates", "Patatas", "Pollo", "Manzanas", "Agua",
)


def upgrade():
    products = op.create_table(
        "products",
        sa.Column("id", sa.BigInteger(), sa.Identity(always=True), primary_key=True),
        sa.Column("name", sa.Text(), nullable=False),
        sa.Column("purchased", sa.Boolean(), nullable=False, server_default=sa.false()),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.func.now()),
        sa.CheckConstraint("btrim(name) <> ''", name="ck_products_name_nonempty"),
    )
    state = op.create_table(
        "list_state",
        sa.Column("id", sa.SmallInteger(), primary_key=True, autoincrement=False),
        sa.Column("version", sa.BigInteger(), nullable=False, server_default=sa.text("1")),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False, server_default=sa.func.now()),
        sa.CheckConstraint("id = 1", name="ck_list_state_singleton"),
        sa.CheckConstraint("version >= 1", name="ck_list_state_version"),
    )
    op.bulk_insert(state, [{"id": 1, "version": 1}])
    for name in NAMES:
        op.bulk_insert(products, [{"name": name, "purchased": False}])


def downgrade():
    # Destructive: only use deliberately on a disposable database.
    op.drop_table("list_state")
    op.drop_table("products")
