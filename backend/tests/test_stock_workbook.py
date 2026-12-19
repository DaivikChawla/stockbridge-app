from datetime import datetime
from io import BytesIO
from uuid import uuid4

import pytest
from openpyxl import Workbook
from sqlmodel import select

from app.db import sessionmaker
from app.models.tables import StockReceipt
from app.stock_workbook import COLUMNS, parse_workbook
from tests.demo_ids import SHARMA_OWNER
from tests.test_stock_intake import PATH, RECEIPT, enabled  # noqa: F401


def workbook(*rows):
    book = Workbook()
    book.active.append(COLUMNS)
    for row in rows:
        book.active.append(row)
    stream = BytesIO()
    book.save(stream)
    return stream.getvalue()


def test_workbook_preserves_editable_values_and_does_not_evaluate_formulas():
    row, = parse_workbook(workbook(["lays_10", 6, 10, "=4+4", "001A", datetime(2027, 3, 31)]))
    assert row.model_dump() == {
        "item_id": "lays_10", "qty": "6", "mrp": "10", "purchase_cost": "",
        "batch_code": "001A", "expiry_on": "2027-03-31",
    }


@pytest.mark.db
@pytest.mark.usefixtures("enabled")
async def test_excel_preview_is_read_only_and_confirmation_is_atomic(client, login, seeded):
    headers = await login(SHARMA_OWNER)
    upload = workbook(["lays_10", 6, 10, 8, "W1", datetime(2027, 3, 31)])
    preview = await client.post(PATH + "/workbook", headers=headers, files={"file": ("stock.xlsx", upload)})
    assert preview.status_code == 200, preview.text
    assert preview.json()[0]["qty"] == "6"
    async with sessionmaker()() as s:
        assert (await s.exec(select(StockReceipt))).first() is None

    rows = [{**RECEIPT, "qty": 7, "batch_code": "W1"}, {**RECEIPT, "qty": 4, "batch_code": "W2", "mrp_paise": 325}]
    headers["Idempotency-Key"] = str(uuid4())
    bad = await client.post(PATH + "/batch", headers=headers, json={"rows": rows})
    assert (bad.status_code, bad.json()["detail"]) == (422, "2")
    async with sessionmaker()() as s:
        assert (await s.exec(select(StockReceipt))).first() is None

    rows[1]["mrp_paise"] = 1000
    result = await client.post(PATH + "/batch", headers=headers, json={"rows": rows})
    assert result.status_code == 201, result.text
    assert result.json() == {"qty": 11}
    assert (await client.post(PATH + "/batch", headers=headers, json={"rows": rows})).json() == result.json()
    async with sessionmaker()() as s:
        assert sorted(r.qty for r in (await s.exec(select(StockReceipt))).all()) == [4, 7]
