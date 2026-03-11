"""Billing-service tool functions for the ReAct agent."""

from langchain_core.tools import tool

from app.core.config import settings
from app.core.http_client import internal_http_client


def make_billing_tools(customer_id: str) -> list:
    """Return a list of billing tools bound to the authenticated customer."""

    @tool
    async def get_current_invoice() -> dict:
        """Fetch the current invoice for the authenticated customer.

        Returns invoice number, billing period, total amount due, due date,
        payment status, and a breakdown of line items by category
        (PLAN_FEE, DATA, VOICE, SMS, TAX, ONE_TIME).

        If no invoice has been generated for the current billing cycle,
        returns the expected invoice date.

        If the account is suspended, returns the outstanding balance and
        indicates that human agent assistance is required.
        """
        async with internal_http_client() as client:
            response = await client.get(
                f"{settings.billing_service_url}/api/v1/billing/invoices/current",
                params={"customerId": customer_id},
            )
            data = response.json()
            if response.status_code == 200:
                return {"status": "found", "invoice": data}
            elif response.status_code == 404:
                return {
                    "status": "no_current_invoice",
                    "message": data.get("message"),
                    "expected_invoice_date": data.get("expectedInvoiceDate"),
                }
            elif response.status_code == 422:
                return {
                    "status": "account_suspended",
                    "message": data.get("message"),
                    "outstanding_balance": data.get("outstandingBalance"),
                }
            else:
                return {"status": "error", "http_status": response.status_code}

    @tool
    async def get_invoice_comparison() -> dict:
        """Compare the current billing cycle to the prior cycle to explain bill changes.

        Returns per-category amount deltas, a flag for overages (usage exceeded the
        plan allowance), and a flag for one-time charges (e.g. activation fees).

        Use this tool when the customer asks why their bill is higher than expected,
        what changed compared to last month, or wants to understand specific charges.
        """
        async with internal_http_client() as client:
            response = await client.get(
                f"{settings.billing_service_url}/api/v1/billing/invoices/comparison",
                params={"customerId": customer_id},
            )
            data = response.json()
            if response.status_code == 200:
                return {"status": "found", "comparison": data}
            elif response.status_code == 404:
                return {
                    "status": "no_invoice",
                    "message": data.get("message"),
                    "expected_invoice_date": data.get("expectedInvoiceDate"),
                }
            else:
                return {"status": "error", "http_status": response.status_code}

    return [get_current_invoice, get_invoice_comparison]
