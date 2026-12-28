from fastapi import FastAPI, HTTPException
from fastapi.responses import Response
from pydantic import BaseModel, Field
from kokoro import KPipeline
import numpy as np
import soundfile as sf
import io, threading
app = FastAPI()
pipeline = KPipeline(lang_code="a")
lock = threading.Lock()
VOICES = ["af_heart","af_bella","af_nicole","am_adam","am_michael"]
class Speech(BaseModel):
    text: str = Field(min_length=1,max_length=5000)
    voice: str = "af_heart"
    speed: float = Field(default=1,ge=0.5,le=2)
@app.get("/voices")
def voices():
    return VOICES
@app.post("/speech")
def speech(req: Speech):
    if req.voice not in VOICES:
        raise HTTPException(400,"Unknown voice")
    with lock:
        chunks = [audio for _,_,audio in pipeline(req.text,voice=req.voice,speed=req.speed)]
    if not chunks:
        raise HTTPException(400,"No audio generated")
    buf=io.BytesIO()
    sf.write(buf,np.concatenate(chunks),24000,format="WAV")
    return Response(buf.getvalue(),media_type="audio/wav")
