"""Read checkpoints only at complete JSON object boundaries, including older delimiters."""
from pathlib import Path
import json

def records(path):
    data = Path(path).read_text(encoding="utf8")
    decoder, offset, rows = json.JSONDecoder(), 0, []
    while offset < len(data):
        if data.startswith(r"\n", offset):
            offset += 2
        elif data[offset].isspace():
            offset += 1
        else:
            record, offset = decoder.raw_decode(data, offset)
            rows.append(record)
    keys = {(r["caseId"], r["variant"]) for r in rows}
    if len(keys) != len(rows):
        raise ValueError("Duplicate evaluation checkpoints")
    return rows

def normalize(path):
    path = Path(path)
    if path.exists():
        temp = path.with_suffix(".tmp")
        temp.write_text("".join(json.dumps(r, ensure_ascii=False) + "\n" for r in records(path)), encoding="utf8")
        temp.replace(path)
