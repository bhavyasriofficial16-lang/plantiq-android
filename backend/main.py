"""PlantIQ backend: receives ESP32 POSTs, serves the latest reading to the app.
Run:  cd backend && python3 -m uvicorn main:app --host 0.0.0.0 --port 8000
(--host 0.0.0.0 is required so the ESP32 and your phone can reach it.)
"""
import time
from fastapi import FastAPI
from pydantic import BaseModel

app = FastAPI()
state = {"seq": 0, "data": None, "at": 0.0}


class SensorData(BaseModel):
    deviceId: str = "plantiq-01"
    soilMoisture: int
    soilRaw: int = 0
    temperature: float
    humidity: float
    distance: float = 0
    personDetected: bool = False


@app.post("/api/sensor-data")
def receive(d: SensorData):
    state["seq"] += 1
    state["data"] = d.model_dump() if hasattr(d, "model_dump") else d.dict()
    state["at"] = time.time()
    print(state["data"])
    return {"ok": True}


@app.get("/api/latest")
def latest():
    if state["data"] is None:
        return {"hasData": False}
    return {"hasData": True, "seq": state["seq"],
            "ageSeconds": int(time.time() - state["at"]), **state["data"]}
