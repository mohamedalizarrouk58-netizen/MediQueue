"""Laboratoire fictif servi en IIOP sur la boucle locale."""
import os
import random
import sys
import threading
import time
import uuid
from pathlib import Path

from omniORB import CORBA
import Lab__POA


class Laboratory(Lab__POA.LabService):
    def __init__(self):
        self.jobs = {}
        self.lock = threading.Lock()

    def submit(self, testName):
        if not testName.strip() or len(testName) > 120:
            raise CORBA.BAD_PARAM()
        reference = uuid.uuid4().hex
        now = time.monotonic()
        with self.lock:
            # Plusieurs connexions IIOP peuvent utiliser le même servant.
            self.jobs = {key: job for key, job in self.jobs.items() if job[0] + 3600 > now}
            self.jobs[reference] = (now + random.uniform(2, 8), testName)
        return reference

    def getResult(self, requestId):
        with self.lock:
            if requestId not in self.jobs:
                raise CORBA.BAD_PARAM()
            ready_at, name = self.jobs[requestId]
            if time.monotonic() < ready_at:
                return ""
            return f"{name} — analyse fictive terminée."


def main():
    orb = CORBA.ORB_init(sys.argv + ["-ORBendPoint", "giop:tcp:127.0.0.1:0"], CORBA.ORB_ID)
    ior_path = Path(__file__).resolve().parent / "lab.ior"
    try:
        poa = orb.resolve_initial_references("RootPOA")
        reference = Laboratory()._this()
        poa._get_the_POAManager().activate()
        temporary = ior_path.with_suffix(".ior.tmp")
        temporary.write_text(orb.object_to_string(reference), encoding="ascii")
        os.replace(temporary, ior_path)
        print(f"Laboratoire prêt. IOR dans {ior_path}", flush=True)
        orb.run()
    except KeyboardInterrupt:
        print("Arrêt du laboratoire.")
    finally:
        orb.destroy()
        if ior_path.exists():
            ior_path.unlink()


if __name__ == "__main__":
    main()
