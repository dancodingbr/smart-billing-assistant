"""Provisioning-service tool functions for the ReAct agent."""

from langchain_core.tools import tool

from app.core.config import settings
from app.core.http_client import internal_http_client


def make_provisioning_tools(customer_id: str, preloaded_plans: dict | None = None) -> list:
    """Return a list of provisioning tools bound to the authenticated customer.

    If preloaded_plans is provided, get_eligible_plans returns it directly
    without making an HTTP call (session pre-load optimisation for US-06).
    """

    @tool
    async def get_eligible_plans() -> dict:
        """Fetch the plans the customer is eligible to switch to.

        Returns the customer's current plan and a list of plans available based
        on their line's network flags and region.

        Use this tool when the customer asks about available plans, wants to
        upgrade or downgrade, or asks what options they have.
        """
        if preloaded_plans is not None:
            return {"status": "found", "eligible_plans": preloaded_plans}

        async with internal_http_client() as client:
            response = await client.get(
                f"{settings.provisioning_service_url}/api/v1/provisioning/plans/eligible",
                params={"customerId": customer_id},
            )
            data = response.json()
            if response.status_code == 200:
                return {"status": "found", "eligible_plans": data}
            elif response.status_code == 404:
                return {"status": "no_line", "message": data.get("message")}
            else:
                return {"status": "error", "http_status": response.status_code}

    @tool
    async def change_plan(plan_id: str) -> dict:
        """Request a plan change for the authenticated customer.

        Upgrades are applied immediately. Downgrades are scheduled for the
        start of the next billing cycle.

        Use this tool only after confirming with the customer which plan they
        want to switch to.

        Args:
            plan_id: The UUID of the plan to switch to.

        Returns the change type (UPGRADE or DOWNGRADE), status (APPLIED or
        SCHEDULED), and effective date.

        If the account has an outstanding balance the change will be blocked.
        If the plan is not eligible for the customer's line it will be rejected.
        """
        async with internal_http_client() as client:
            response = await client.post(
                f"{settings.provisioning_service_url}/api/v1/provisioning/plans/change",
                json={"customerId": customer_id, "planId": plan_id},
            )
            data = response.json()
            if response.status_code == 200:
                return {"status": "success", "change": data}
            elif response.status_code == 422:
                code = data.get("code", "")
                if code == "DELINQUENCY_BLOCK":
                    return {
                        "status": "blocked",
                        "reason": "delinquency",
                        "message": data.get("message"),
                    }
                else:
                    return {
                        "status": "ineligible",
                        "reason": code,
                        "message": data.get("message"),
                    }
            elif response.status_code == 404:
                return {"status": "not_found", "message": data.get("message")}
            else:
                return {"status": "error", "http_status": response.status_code}

    return [get_eligible_plans, change_plan]
