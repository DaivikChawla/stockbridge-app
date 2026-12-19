"""Read the stock intake Excel template without evaluating formulas or writing stock."""
from __future__ import annotations

from datetime import datetime
from io import BytesIO
from xml.etree.ElementTree import ParseError
from zipfile import BadZipFile, ZipFile

from defusedxml.common import DefusedXmlException
from openpyxl import load_workbook
from openpyxl.utils.exceptions import InvalidFileException
from pydantic import BaseModel

from app.errors import ApiError

MAX_ROWS = 100
MAX_UPLOAD = 512 * 1024
MAX_UNPACKED = 8 * 1024 * 1024
COLUMNS = ("item_id", "qty", "mrp", "purchase_cost", "batch_code", "expiry_on")


class StockWorkbookRow(BaseModel):
    item_id: str
    qty: str
    mrp: str
    purchase_cost: str
    batch_code: str
    expiry_on: str


def _text(value: object) -> str:
    if value is None:
        return ""
    if isinstance(value, datetime):
        return value.date().isoformat()
    return str(value).strip()[:200]


def parse_workbook(raw: bytes) -> list[StockWorkbookRow]:
    if len(raw) > MAX_UPLOAD:
        raise ApiError(422, "workbook_too_large", "Use an Excel file under 512 KB")
    try:
        with ZipFile(BytesIO(raw)) as archive:
            parts = archive.infolist()
            if len(parts) > 200 or sum(part.file_size for part in parts) > MAX_UNPACKED:
                raise ApiError(422, "workbook_too_large", "Use the small stock intake template")
        book = load_workbook(BytesIO(raw), read_only=True, keep_links=False)
        try:
            sheet = book.worksheets[0]
            sheet.reset_dimensions()
            rows = sheet.iter_rows(min_col=1, max_col=len(COLUMNS))
            header = next(rows, ())
            if tuple(_text(cell.value) for cell in header) != COLUMNS:
                raise ApiError(422, "workbook_headers", "Use the stock intake template columns")
            drafts = []
            for index, cells in enumerate(rows, start=1):
                if index > MAX_ROWS:
                    raise ApiError(422, "workbook_rows", "Use at most 100 rows")
                values = ["" if cell.data_type in ("f", "e") else _text(cell.value) for cell in cells]
                if any(cell.value is not None for cell in cells):
                    drafts.append(StockWorkbookRow(**dict(zip(COLUMNS, values, strict=True))))
        finally:
            book.close()
    except (BadZipFile, DefusedXmlException, InvalidFileException, ParseError, KeyError, IndexError, ValueError, OSError) as exc:
        raise ApiError(422, "workbook_invalid", "Choose a readable .xlsx workbook") from exc
    if not drafts:
        raise ApiError(422, "workbook_empty", "Add at least one stock row")
    return drafts
