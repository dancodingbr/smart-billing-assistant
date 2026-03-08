from fastapi import FastAPI

app = FastAPI(title="Smart Billing Assistant — Agent Service")


@app.get("/health")
async def health():
    return {"status": "UP"}
