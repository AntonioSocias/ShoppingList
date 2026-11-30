from pydantic import BaseModel, ConfigDict, StrictBool


class ProductUpdate(BaseModel):
    model_config = ConfigDict(extra="forbid")
    purchased: StrictBool


class ProductResponse(BaseModel):
    id: str
    name: str
    purchased: bool


class SnapshotResponse(BaseModel):
    version: str
    products: list[ProductResponse]
