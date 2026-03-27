"""
Observability tests: structlog configuration and PII absence.
"""

import pytest
import structlog
import structlog.testing


def test_configure_logging_is_importable():
    """app.core.logging must export a configure_logging callable."""
    from app.core.logging import configure_logging  # noqa: F401

    assert callable(configure_logging)


def test_get_logger_is_importable():
    """app.core.logging must export a get_logger callable."""
    from app.core.logging import get_logger  # noqa: F401

    assert callable(get_logger)


@pytest.mark.asyncio
async def test_no_financial_pii_in_billing_tool_logs(respx_mock):
    """Billing tools must not log invoice amounts or payment amounts."""
    import httpx

    from app.tools.billing import make_billing_tools

    invoice_data = {
        "invoiceId": "inv-abc",
        "customerId": "cust-123",
        "totalAmount": "149.99",
        "billingPeriodStart": "2026-02-01",
        "billingPeriodEnd": "2026-02-28",
        "lineItems": [{"category": "PLAN_FEE", "description": "Basic Plan", "amount": "49.99"}],
    }

    from app.core.config import settings

    respx_mock.get(
        f"{settings.billing_service_url}/api/v1/billing/invoices/current",
        params={"customerId": "cust-123"},
    ).mock(return_value=httpx.Response(200, json=invoice_data))

    tools = make_billing_tools("cust-123")
    get_current_invoice_tool = next(t for t in tools if t.name == "get_current_invoice")

    with structlog.testing.capture_logs() as captured:
        await get_current_invoice_tool.ainvoke({})

    financial_values = {"149.99", "49.99"}
    financial_fields = {"totalAmount", "amount", "paidAmount", "outstandingAmount"}

    for log_entry in captured:
        log_str = str(log_entry)
        for value in financial_values:
            assert value not in log_str, (
                f"Log entry must not contain financial amount '{value}': {log_entry}"
            )
        for field in financial_fields:
            assert field not in log_str, (
                f"Log entry must not contain financial field name '{field}': {log_entry}"
            )


@pytest.mark.asyncio
async def test_customer_id_in_structlog_context(respx_mock):
    """get_logger must bind customer_id so it appears in log events."""
    import httpx

    from app.core.config import settings
    from app.core.logging import get_logger

    respx_mock.get(
        f"{settings.billing_service_url}/api/v1/billing/invoices/current",
        params={"customerId": "cust-456"},
    ).mock(return_value=httpx.Response(404))

    log = get_logger(customer_id="cust-456", session_id="sess-789")

    with structlog.testing.capture_logs() as captured:
        log.info("test_event", action="check")

    assert len(captured) == 1
    assert captured[0]["customer_id"] == "cust-456"
    assert captured[0]["session_id"] == "sess-789"
    assert captured[0]["event"] == "test_event"
