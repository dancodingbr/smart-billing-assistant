"""Billing-service tool functions for the ReAct agent."""

from langchain_core.tools import tool

from app.core.config import settings
from app.core.http_client import internal_http_client


def make_billing_tools(customer_id: str, preloaded_invoice: dict | None = None) -> list:
    """Return a list of billing tools bound to the authenticated customer.

    If preloaded_invoice is provided, get_current_invoice returns it directly
    without making an HTTP call (session pre-load optimisation for US-06).
    """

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
        if preloaded_invoice is not None:
            return {"status": "found", "invoice": preloaded_invoice}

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

    @tool
    async def file_dispute(invoice_id: str, line_item_id: str, reason: str) -> dict:
        """File a dispute for a specific charge on an invoice line item.

        Use this tool when the customer reports a charge they believe is incorrect
        and wants to formally dispute it. The dispute is registered as a ticket that
        the billing team will review within 5 business days.

        Args:
            invoice_id: The ID of the invoice containing the disputed charge.
            line_item_id: The ID of the specific line item to dispute.
            reason: The customer's explanation of why the charge is incorrect.

        If the charge is older than 90 days the dispute will be rejected.
        If an open dispute already exists for this charge it will be blocked.
        """
        async with internal_http_client() as client:
            response = await client.post(
                f"{settings.billing_service_url}/api/v1/billing/disputes",
                json={
                    "customerId": customer_id,
                    "invoiceId": invoice_id,
                    "lineItemId": line_item_id,
                    "reason": reason,
                },
            )
            data = response.json()
            if response.status_code == 201:
                return {
                    "status": "filed",
                    "dispute_id": data.get("disputeId"),
                    "sla_days": 5,
                    "message": (
                        f"Your dispute has been filed. Reference: {data.get('disputeId')}. "
                        "Our billing team will review it within 5 business days."
                    ),
                }
            elif response.status_code == 409:
                return {"status": "duplicate", "message": data.get("message")}
            elif response.status_code == 422:
                return {"status": "window_expired", "message": data.get("message")}
            else:
                return {"status": "error", "http_status": response.status_code}

    @tool
    async def get_dispute_status(dispute_id: str) -> dict:
        """Check the current status of a previously filed dispute.

        Use this tool when the customer asks about the status of a dispute they
        previously filed.

        Args:
            dispute_id: The dispute reference ID returned when the dispute was filed.

        Returns the current status: OPEN (under review), RESOLVED (refunded/accepted),
        or REJECTED (denied).
        """
        async with internal_http_client() as client:
            response = await client.get(
                f"{settings.billing_service_url}/api/v1/billing/disputes/{dispute_id}",
            )
            data = response.json()
            if response.status_code == 200:
                return {"status": "found", "dispute": data}
            elif response.status_code == 404:
                return {"status": "not_found", "message": f"Dispute {dispute_id} not found."}
            else:
                return {"status": "error", "http_status": response.status_code}

    @tool
    async def get_payment_status() -> dict:
        """Check the customer's most recent payment status.

        Returns one of three statuses:
        - PAID: the invoice has been paid in full
        - PENDING: payment is due but not yet received
        - OUTSTANDING: payment has not been made

        The response includes the last_updated timestamp (which reflects overnight
        batch processing lag) and an overdue flag when status is OUTSTANDING and
        the due date has passed.

        Use this tool when the customer asks whether their payment was received,
        what their current payment status is, or if they are worried about a
        late payment or overdue balance.
        """
        async with internal_http_client() as client:
            response = await client.get(
                f"{settings.billing_service_url}/api/v1/billing/payments/status",
                params={"customerId": customer_id},
            )
            data = response.json()
            if response.status_code == 200:
                return {
                    "status": "found",
                    "payment": data,
                    "last_updated": data.get("lastUpdatedAt"),
                }
            elif response.status_code == 404:
                return {"status": "not_found"}
            else:
                return {"status": "error", "http_status": response.status_code}

    return [
        get_current_invoice,
        get_invoice_comparison,
        file_dispute,
        get_dispute_status,
        get_payment_status,
    ]
