"""Export only the source passages of the temporary database for blind grading."""
import json
import sys
from pathlib import Path
import psycopg

scratch, out = map(Path, sys.argv[1:3])
with psycopg.connect(host="127.0.0.1", port=58943, dbname="postgres", user="fixture") as conn:
    actual=Path(conn.execute("show data_directory").fetchone()[0]).resolve()
    if actual != (scratch/"cluster").resolve():
        raise SystemExit("Wrong cluster")
    rows=conn.execute("""select source_type, coalesce(grammar_code, title), title,content
        from kb_chunk order by source_id""")
    with (out/"corpus.jsonl").open("w", encoding="utf8") as writer:
        for typ,key,title,body in rows:
            writer.write(json.dumps(dict(type=typ,key=key,title=title,content=body),ensure_ascii=False)+"\n")
