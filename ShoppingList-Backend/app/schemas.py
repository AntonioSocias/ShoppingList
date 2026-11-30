from uuid import UUID

from pydantic import BaseModel, ConfigDict, StrictBool, StrictStr, field_validator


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


class SyncRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    operation_id: StrictStr
    product_id: StrictStr
    purchased: StrictBool

    @field_validator("operation_id")
    @classmethod
    def canonical_uuid(cls, value: str) -> str:
        if str(UUID(value)) != value:
            raise ValueError("Expected canonical lowercase UUID")
        return value


class SyncAck(BaseModel):
    operation_id: str
    applied_version: str


class SyncResponse(BaseModel):
    ack: SyncAck
    snapshot: SnapshotResponse
