"""Unit checks without a running database; use the application environment."""
import unittest

from fastapi import HTTPException
from pydantic import ValidationError

from app.products import parse_product_id
from app.schemas import ProductUpdate


class ContractTest(unittest.TestCase):
    def test_valid_ids(self):
        for value in ("1", "10", "9007199254740993", "9223372036854775807"):
            self.assertEqual(parse_product_id(value), int(value))

    def test_invalid_ids(self):
        for value in ("0", "-1", "01", "1.0", "a", "9223372036854775808", "9" * 100):
            with self.subTest(value=value), self.assertRaises(HTTPException) as error:
                parse_product_id(value)
            self.assertEqual(error.exception.status_code, 422)

    def test_strict_boolean(self):
        for value in (True, False):
            self.assertIs(ProductUpdate(purchased=value).purchased, value)
        for value in (1, 0, "true", None):
            with self.subTest(value=value), self.assertRaises(ValidationError):
                ProductUpdate(purchased=value)

    def test_extra_and_missing_fields(self):
        for value in ({}, {"purchased": True, "name": "other"}):
            with self.assertRaises(ValidationError):
                ProductUpdate.model_validate(value)


if __name__ == "__main__":
    unittest.main()
