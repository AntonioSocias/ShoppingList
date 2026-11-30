import unittest
from pydantic import ValidationError
from app.schemas import SyncRequest

VALID = {"operation_id": "a84b3e29-1e62-4f9b-95fa-c657192cb204", "product_id": "1", "purchased": True}


class SyncContractTest(unittest.TestCase):
    def test_valid_request(self):
        self.assertEqual(SyncRequest.model_validate(VALID).model_dump(), VALID)

    def test_invalid_uuid(self):
        for value in ("invalid", VALID["operation_id"].upper(), VALID["operation_id"].replace("-", ""), 1, None):
            with self.subTest(value=value), self.assertRaises(ValidationError):
                SyncRequest.model_validate({**VALID, "operation_id": value})

    def test_strict_types_and_extra(self):
        for changes in ({"product_id": 1}, {"purchased": 1}, {"purchased": "true"}, {"extra": True}):
            with self.subTest(changes=changes), self.assertRaises(ValidationError):
                SyncRequest.model_validate({**VALID, **changes})

    def test_missing_fields(self):
        for key in VALID:
            with self.subTest(key=key), self.assertRaises(ValidationError):
                SyncRequest.model_validate({k: v for k, v in VALID.items() if k != key})
