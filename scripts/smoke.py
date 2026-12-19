"""Run with Python 3.10+ from a checkout. Only the temporary Compose project is removed."""
import concurrent.futures
import datetime as dt
import http.cookiejar
import json
import os
from pathlib import Path
import secrets
import subprocess
import urllib.error
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parents[1]


class Session:
    def __init__(self, base):
        self.base = base
        self.http = urllib.request.build_opener(
            urllib.request.ProxyHandler({}), urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar())
        )

    def call(self, path, body=None, expected=(200,), form=False):
        headers = {}
        data = None
        if body is not None:
            _, csrf = self.call('/api/auth/csrf')
            headers[csrf['headerName']] = csrf['token']
            headers['Content-Type'] = 'application/x-www-form-urlencoded' if form else 'application/json'
            data = (urllib.parse.urlencode(body) if form else json.dumps(body)).encode()
        req = urllib.request.Request(self.base + path, data=data, headers=headers)
        try:
            result = self.http.open(req, timeout=20)
        except urllib.error.HTTPError as error:
            result = error
        with result:
            if result.code not in expected:
                raise RuntimeError(f'{path} returned {result.code}, expected {expected}')
            raw = result.read()
            return result.code, json.loads(raw) if raw and result.code < 400 else None


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def exercise(base, grant):
    sessions = [Session(base) for _ in range(3)]
    for index, session in enumerate(sessions):
        account = dict(email=secrets.token_hex(10) + '@example.org', password=secrets.token_urlsafe(24))
        session.call('/api/auth/register', account, (201,))
        if index == 0:
            grant(account['email'])
        session.call('/api/auth/login', account, (204,), form=True)
    admin, one, two = sessions
    venue = dict(name='Test hall', city='Gwalior')
    one.call('/api/admin/venues', venue, (403,))
    _, venue = admin.call('/api/admin/venues', venue, (201,))
    starts = dt.datetime.now(dt.timezone.utc) + dt.timedelta(days=2)
    _, show = admin.call('/api/admin/events', dict(venueId=venue['id'], title='Smoke test',
                                                   startsAt=starts.isoformat()), (201,))
    path = f"/api/events/{show['id']}"
    _, seat = admin.call('/api/admin' + path[4:] + '/seats', dict(label='A1', pricePaise=12500), (201,))
    require(one.call(path)[1]['title'] == 'Smoke test', 'Event lookup failed')
    seat_id = seat['id']

    def hold(session):
        return session.call('/api/holds', {'seatId': seat_id}, (200, 409))[0]

    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        statuses = list(pool.map(hold, [one, two]))
    require(sorted(statuses) == [200, 409], f'Unexpected hold responses {statuses}')
    winner, other = (one, two) if statuses[0] == 200 else (two, one)
    require(not other.call(path + '/seats')[1][0]['available'], 'Held seat still available')
    _, quote = winner.call(f'/api/bookings/quote?seatId={seat_id}')
    require(quote['totalPaise'] == 13000, 'Incorrect booking fee')
    request = dict(seatId=seat_id, expectedTotalPaise=quote['totalPaise'])
    other.call('/api/bookings/confirm', request, (409,))
    _, receipt = winner.call('/api/bookings/confirm', request)
    require(winner.call('/api/bookings/confirm', request)[1]['id'] == receipt['id'], 'Duplicate receipt')
    require(other.call('/api/bookings')[1]['total'] == 0, 'Cross-account booking leak')
    payment = f"/api/bookings/{receipt['id']}/demo-payment"
    other.call(payment, expected=(404,))
    for scenario, status in [('DECLINE', 'DEMO_DECLINED'), ('APPROVE', 'DEMO_APPROVED')]:
        _, result = winner.call(payment, dict(scenario=scenario, expectedAmountPaise=13000))
        require(result['status'] == status, 'Incorrect simulated payment status')
    _, history = winner.call('/api/bookings')
    require(history['total'] == 1 and history['items'][0]['paymentStatus'] == 'DEMO_APPROVED',
            'Booking history mismatch')
    print('PASS: authentication, roles, seat contention, confirmation, history and demo payments')


def main():
    project = 'seatlock-test-' + secrets.token_hex(6)
    env = dict(os.environ, DB_PASSWORD=secrets.token_hex(24), WEB_PORT='0',
               DEMO_PAYMENTS_ENABLED='true', BOOKING_FEE_PAISE='500')

    def compose(*args, capture=False):
        return subprocess.run(['docker', 'compose', '-p', project, '-f', 'compose.yaml', *args],
                              env=env, cwd=ROOT, check=True, text=True,
                              stdout=subprocess.PIPE if capture else None).stdout

    def grant(email):
        # Generated here, never accepted from command-line input.
        compose('exec', '-T', 'db', 'psql', '-v', 'ON_ERROR_STOP=1', '-U', 'seatlock', '-d', 'seatlock',
                '-c', f"UPDATE app_users SET is_admin = true WHERE email = '{email}'")

    compose('config', '--quiet')
    try:
        compose('up', '--build', '--wait', '--wait-timeout', '180')
        port = int(compose('port', 'web', '8080', capture=True).strip().rsplit(':', 1)[1])
        base = f'http://127.0.0.1:{port}'
        with Session(base).http.open(base, timeout=10) as response:
            require(b'id="root"' in response.read(), 'Frontend unavailable')
        exercise(base, grant)
    finally:
        compose('down', '--volumes')


if __name__ == '__main__':
    main()
