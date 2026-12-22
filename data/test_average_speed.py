"""Average-speed (Tutor) sections of road_notes.py (#155)."""
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(__file__))
import road_notes  # noqa: E402

# Gantries on the A1 near Milan (Italy), and one near Zurich (Switzerland).
OPL = """\
n1 v1 dV c1 t2024-01-01T00:00:00Z i1 uA T x9.100000 y45.400000
n2 v1 dV c1 t2024-01-01T00:00:00Z i1 uA T x9.200000 y45.450000
n3 v1 dV c1 t2024-01-01T00:00:00Z i1 uA Tenforcement=average_speed x9.150000 y45.420000
n4 v1 dV c1 t2024-01-01T00:00:00Z i1 uA T x8.500000 y47.400000
n5 v1 dV c1 t2024-01-01T00:00:00Z i1 uA T x8.600000 y47.450000
r10 v1 dV c1 t2024-01-01T00:00:00Z i1 uA Ttype=enforcement,enforcement=average_speed,maxspeed=130,name=Tutor%20A1 Mn1@from,n2@to,n3@device
r11 v1 dV c1 t2024-01-01T00:00:00Z i1 uA Ttype=enforcement,enforcement=average_speed Mn1@from,n2@to
r12 v1 dV c1 t2024-01-01T00:00:00Z i1 uA Ttype=enforcement,enforcement=maxspeed Mn1@from,n2@to
r13 v1 dV c1 t2024-01-01T00:00:00Z i1 uA Ttype=enforcement,enforcement=average_speed Mn1@from,n2@from,n3@device
r14 v1 dV c1 t2024-01-01T00:00:00Z i1 uA Ttype=enforcement,enforcement=average_speed Mn1@from
r15 v1 dV c1 t2024-01-01T00:00:00Z i1 uA Ttype=enforcement,enforcement=average_speed Mn4@from,n5@to
r16 v1 dV c1 t2024-01-01T00:00:00Z i1 uA Ttype=enforcement,enforcement=average_speed Mn1@from,n99@to
r17 v1 dV c1 t2024-01-01T00:00:00Z i1 uA Ttype=route,enforcement=average_speed Mn1@from,n2@to
w5 v1 dV c1 t2024-01-01T00:00:00Z i1 uA T Nn1,n2
""".splitlines(keepends=True)


def italy_only():
    return road_notes.camera_country_check(road_notes.load_borders())


class AverageSpeedTest(unittest.TestCase):
    def test_keeps_the_from_and_to_nodes_and_the_limit(self):
        found = {s["id"]: s for s in road_notes.average_speed(OPL)}
        self.assertEqual({"from": [9.1, 45.4], "to": [9.2, 45.45], "maxspeed": "130", "id": "r10"}, found["r10"])
        # No maxspeed tag: no limit in the file, never a guess.
        self.assertNotIn("maxspeed", found["r11"])

    def test_only_average_speed_relations_with_one_from_and_one_to_node(self):
        ids = [s["id"] for s in road_notes.average_speed(OPL)]
        self.assertEqual(["r10", "r11", "r15"], ids)
        for skipped in ("r12", "r13", "r14", "r17"):
            self.assertNotIn(skipped, ids)
        # A member node that is not in the file cannot be placed.
        self.assertNotIn("r16", ids)

    def test_italy_only(self):
        ids = [s["id"] for s in road_notes.average_speed(OPL, italy_only())]
        self.assertEqual(["r10", "r11"], ids)

    def test_sorted_by_id(self):
        ids = [s["id"] for s in road_notes.average_speed(reversed(OPL))]
        self.assertEqual(sorted(ids), ids)

    def test_escaped_values_are_read(self):
        self.assertEqual({"a b": "c,d"}, road_notes.opl_tags("a%20%b=c%2c%d"))

    def test_json_has_the_key_only_with_the_opl_file(self):
        with tempfile.TemporaryDirectory() as tmp:
            src = os.path.join(tmp, "in.geojsonseq")
            opl = os.path.join(tmp, "in.opl")
            out = os.path.join(tmp, "out.json")
            open(src, "w").close()
            with open(opl, "w", encoding="utf-8") as f:
                f.writelines(OPL)
            def read():
                with open(out, encoding="utf-8") as f:
                    return json.load(f)
            road_notes.main(["road_notes.py", src, out, "2026-01-01"])
            self.assertNotIn("averageSpeed", read())
            road_notes.main(["road_notes.py", src, out, "2026-01-01", "--average-speed", opl])
            data = read()
            self.assertEqual(["r10", "r11"], [s["id"] for s in data["averageSpeed"]])
            self.assertEqual(road_notes.FORMAT, data["format"])


if __name__ == "__main__":
    unittest.main()
