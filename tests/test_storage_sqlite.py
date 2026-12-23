#!/usr/bin/env python3
"""Persistência: SQLite real, ficheiro temporário, DDL da app. Não é um teste Android."""
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest

SOURCE = Path(__file__).resolve().parents[1] / 'app/src/main/java/pt/rotadiaria/app/DriveStore.java'

def ddl():
    body = SOURCE.read_text(encoding='utf-8').split('String[] SCHEMA = {', 1)[1].split('\n    };', 1)[0]
    return [json.loads(line.strip().rstrip(',')) for line in body.splitlines() if line.strip()]

class Journal(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.file = Path(self.tmp.name) / 'journal.db'
        self.open_db()
        for statement in ddl(): self.db.execute(statement)

    def open_db(self):
        self.db = sqlite3.connect(str(self.file), isolation_level=None)
        self.db.execute('PRAGMA foreign_keys=ON')

    def tearDown(self):
        self.db.close(); self.tmp.cleanup()

    def shift(self, start=1000, end=0):
        return self.db.execute('INSERT INTO shifts(start_ms,end_ms) VALUES(?,?)', (start,end)).lastrowid

    def trip(self, shift_id, start=2000, end=0):
        return self.db.execute('INSERT INTO trips(shift_id,start_ms,end_ms,platform,paid) VALUES(?,?,?,?,?)', (shift_id,start,end,'Pessoal',0)).lastrowid

    def point(self, trip_id, stamp, step):
        self.db.execute('INSERT INTO points VALUES(?,?,?,?,?,?)',(trip_id,stamp,10.0,12.0,4.0,step))

    def scalar(self, sql): return self.db.execute(sql).fetchone()[0]

    def test_closed_and_adjacent_shifts_and_overlap(self):
        self.shift(10,20); self.shift(20,30); self.shift(30)
        for start,end in ((15,19),(11,29),(25,40),(35,40),(40,0),(1,40)):
            with self.assertRaises(sqlite3.IntegrityError): self.shift(start,end)
        self.assertEqual(self.scalar('SELECT count(*) FROM shifts'),3)

    def test_manual_trips_inside_shift_and_nonoverlapping(self):
        s=self.shift(100,300); self.trip(s,200,250); self.trip(s,250,275)
        for start,end in ((10,160),(290,330),(300,0),(180,210),(210,245),(180,300),(260,280)):
            with self.assertRaises(sqlite3.IntegrityError): self.trip(s,start,end)
        self.assertEqual(self.scalar('SELECT count(*) FROM trips'),2)

    def test_missing_parent_and_single_active_trip(self):
        s=self.shift(); self.trip(s)
        with self.assertRaises(sqlite3.IntegrityError): self.trip(999,2100,2300)
        with self.assertRaises(sqlite3.IntegrityError): self.trip(s,2200)

    def test_active_deletion_guards_and_cascade(self):
        s=self.shift(); t=self.trip(s); self.point(t,2100,0)
        for sql in ('DELETE FROM shifts', 'DELETE FROM trips', 'UPDATE shifts SET end_ms=4000'):
            with self.assertRaises(sqlite3.IntegrityError): self.db.execute(sql)
        self.db.execute('UPDATE trips SET end_ms=3500')
        with self.assertRaises(sqlite3.IntegrityError): self.db.execute('UPDATE shifts SET end_ms=3100')
        self.db.execute('UPDATE shifts SET end_ms=4000'); self.db.execute('DELETE FROM shifts')
        for tab in ('shifts','trips','points'): self.assertEqual(self.scalar('SELECT count(*) FROM '+tab),0)
        self.assertEqual(self.db.execute('PRAGMA foreign_key_check').fetchall(),[])

    def test_route_late_closed_and_duplicate_points(self):
        s=self.shift(); t=self.trip(s); self.point(t,2100,0); self.point(t,2200,123.45); self.point(t,2300,0)
        with self.assertRaises(sqlite3.IntegrityError): self.point(t,1900,10)
        with self.assertRaises(sqlite3.IntegrityError): self.point(t,2200,123.45)
        with self.assertRaises(sqlite3.IntegrityError): self.db.execute('UPDATE trips SET end_ms=2250')
        self.db.execute('UPDATE trips SET end_ms=2400')
        with self.assertRaises(sqlite3.IntegrityError): self.point(t,2500,100)
        self.assertAlmostEqual(self.scalar('SELECT meters FROM trips'),123.45)

    def test_atomic_distance_update_and_limit(self):
        t=self.trip(self.shift()); self.point(t,2100,0); self.point(t,2300,40)
        with self.assertRaises(sqlite3.IntegrityError): self.point(t,2400,50000000)
        self.assertEqual(self.scalar('SELECT meters FROM trips'),40)
        self.assertEqual(self.scalar('SELECT count(*) FROM points'),2)
        self.db.execute('BEGIN'); self.point(t,2500,100); self.db.execute('ROLLBACK')
        self.assertEqual(self.scalar('SELECT meters FROM trips'),40)
        self.assertEqual(self.scalar('SELECT count(*) FROM points'),2)

    def test_money_range_bounds_and_bad_route(self):
        t=self.trip(self.shift());
        for col,val in (('revenue',-1),('costs',1000000000),('meters',-1),('paid',2),('manual',-1)):
            with self.assertRaises(sqlite3.IntegrityError): self.db.execute('UPDATE trips SET '+col+'=?',(val,))
        for lat,lon,acc in ((91,0,20),(0,-181,20),(0,0,-1),(float('nan'),0,2)):
            with self.assertRaises(sqlite3.IntegrityError): self.db.execute('INSERT INTO points VALUES(?,?,?,?,?,0)',(t,2400,lat,lon,acc))

    def test_manual_override_keeps_trace_and_data_survives_reopen(self):
        s=self.shift(); t=self.trip(s); self.point(t,2000,0); self.point(t,3000,245.4)
        self.db.execute('UPDATE trips SET end_ms=4000,revenue=1498,costs=718,note=?',('Notas: ação e serviço.',))
        self.db.execute('UPDATE trips SET manual=1,meters=1300'); self.db.execute('UPDATE shifts SET end_ms=4100')
        self.db.close(); self.open_db()
        self.assertEqual(self.db.execute('SELECT manual,meters,revenue,costs,note FROM trips').fetchone(),(1,1300,1498,718,'Notas: ação e serviço.'))
        self.assertEqual(self.db.execute('SELECT stamp,step FROM points ORDER BY stamp').fetchall(),[(2000,0),(3000,245.4)])
        self.assertEqual(self.scalar('PRAGMA integrity_check'),'ok')

    def test_interrupted_transaction_does_not_survive_reopen(self):
        t=self.trip(self.shift()); self.db.execute('BEGIN'); self.point(t,2300,55); self.db.close(); self.open_db()
        self.assertEqual(self.scalar('SELECT count(*) FROM points'),0); self.assertEqual(self.scalar('SELECT meters FROM trips'),0)
        self.assertEqual(self.scalar('SELECT count(*) FROM trips WHERE end_ms=0'),1)

if __name__ == '__main__':
    print('Host SQLite '+sqlite3.sqlite_version+'; esquema original de DriveStore.java; apenas dados sintéticos.',flush=True)
    unittest.main(verbosity=2)
