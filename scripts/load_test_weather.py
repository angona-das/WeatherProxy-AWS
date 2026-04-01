#!/usr/bin/env python3
"""
Load test for the Weather Proxy JSON endpoint.

By default runs 100 GETs with 100 different city query params, prints latency per call,
then average, p50, p90, and p99.

Usage (from repo root, app running on 8080):
  python scripts/load_test_weather.py
  python scripts/load_test_weather.py -n 100 -c 10
  python scripts/load_test_weather.py --url "http://localhost:8080/api/weather/proxy?city=Paris&units=metric"  # same URL every time

On Windows if `python` is missing, try: py -3 scripts/load_test_weather.py ...
"""

from __future__ import annotations

import argparse
import math
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from typing import NamedTuple

# 100 distinct locations (mix of well-known cities worldwide). Order is stable per run.
CITIES_100: tuple[str, ...] = (
    "London",
    "Paris",
    "Tokyo",
    "New York",
    "Sydney",
    "Berlin",
    "Mumbai",
    "Cairo",
    "Sao Paulo",
    "Toronto",
    "Singapore",
    "Dubai",
    "Los Angeles",
    "Chicago",
    "Mexico City",
    "Moscow",
    "Seoul",
    "Bangkok",
    "Istanbul",
    "Johannesburg",
    "Madrid",
    "Rome",
    "Amsterdam",
    "Vienna",
    "Warsaw",
    "Stockholm",
    "Oslo",
    "Helsinki",
    "Dublin",
    "Lisbon",
    "Athens",
    "Prague",
    "Budapest",
    "Bucharest",
    "Copenhagen",
    "Brussels",
    "Zurich",
    "Geneva",
    "Munich",
    "Frankfurt",
    "Hamburg",
    "Manchester",
    "Edinburgh",
    "Barcelona",
    "Lyon",
    "Marseille",
    "Milan",
    "Naples",
    "Brisbane",
    "Melbourne",
    "Perth",
    "Auckland",
    "Wellington",
    "Jakarta",
    "Manila",
    "Ho Chi Minh City",
    "Hanoi",
    "Kuala Lumpur",
    "Hong Kong",
    "Shanghai",
    "Beijing",
    "Guangzhou",
    "Shenzhen",
    "Taipei",
    "Osaka",
    "Kyoto",
    "Sapporo",
    "Delhi",
    "Bengaluru",
    "Chennai",
    "Hyderabad",
    "Kolkata",
    "Karachi",
    "Lahore",
    "Dhaka",
    "Tehran",
    "Riyadh",
    "Tel Aviv",
    "Jerusalem",
    "Nairobi",
    "Lagos",
    "Accra",
    "Casablanca",
    "Algiers",
    "Buenos Aires",
    "Santiago",
    "Lima",
    "Bogota",
    "Quito",
    "Caracas",
    "Havana",
    "San Juan",
    "Vancouver",
    "Montreal",
    "Calgary",
    "Houston",
    "Phoenix",
    "Philadelphia",
    "San Antonio",
    "San Diego",
    "Dallas",
    "San Jose",
    "Denver",
    "Boston",
    "Atlanta",
    "Miami",
    "Seattle",
)


class Result(NamedTuple):
    index: int
    ok: bool
    latency_ms: float
    city: str


def percentile_linear(sorted_values: list[float], p: float) -> float:
    """Linear-interpolation percentile (same spirit as numpy default), p in [0, 100]."""
    if not sorted_values:
        return float("nan")
    vals = sorted_values
    n = len(vals)
    if n == 1:
        return vals[0]
    h = (n - 1) * (p / 100.0)
    lo = int(math.floor(h))
    hi = int(math.ceil(h))
    if lo == hi:
        return vals[lo]
    return vals[lo] + (vals[hi] - vals[lo]) * (h - lo)


def build_proxy_url(base_url: str, city: str, units: str) -> str:
    """Build URL; base may be path-only host or already include query (params merged / overridden)."""
    parsed = urllib.parse.urlsplit(base_url.strip())
    q = dict(urllib.parse.parse_qsl(parsed.query, keep_blank_values=True))
    q["city"] = city
    q["units"] = units
    new_query = urllib.parse.urlencode(q, quote_via=urllib.parse.quote)
    path = parsed.path or "/"
    return urllib.parse.urlunsplit((parsed.scheme, parsed.netloc, path, new_query, parsed.fragment))


def cities_for_run(n: int) -> list[str]:
    return [CITIES_100[i % len(CITIES_100)] for i in range(n)]


def fetch_once(url: str, timeout_s: float) -> tuple[bool, float]:
    start = time.perf_counter()
    try:
        req = urllib.request.Request(url, method="GET", headers={"Accept": "application/json"})
        with urllib.request.urlopen(req, timeout=timeout_s) as resp:
            resp.read()
            status_code = resp.status
        elapsed_ms = (time.perf_counter() - start) * 1000.0
        return status_code < 400, elapsed_ms
    except urllib.error.HTTPError:
        elapsed_ms = (time.perf_counter() - start) * 1000.0
        return False, elapsed_ms
    except Exception:
        elapsed_ms = (time.perf_counter() - start) * 1000.0
        return False, elapsed_ms


def run_sequential(urls: list[tuple[int, str, str]], timeout_s: float) -> list[Result]:
    out: list[Result] = []
    n = len(urls)
    for idx, city, url in urls:
        ok, ms = fetch_once(url, timeout_s)
        out.append(Result(idx, ok, ms, city))
        status = "OK" if ok else "FAIL"
        print(f"  request {idx + 1}/{n}  {city!r}: {ms:8.2f} ms  {status}")
    return out


def run_concurrent(urls: list[tuple[int, str, str]], concurrency: int, timeout_s: float) -> list[Result]:
    out: list[Result] = []
    n = len(urls)

    def task(entry: tuple[int, str, str]) -> Result:
        idx, city, url = entry
        ok, ms = fetch_once(url, timeout_s)
        return Result(idx, ok, ms, city)

    with ThreadPoolExecutor(max_workers=concurrency) as pool:
        futures = [pool.submit(task, entry) for entry in urls]
        done = 0
        for fut in as_completed(futures):
            r = fut.result()
            out.append(r)
            done += 1
            status = "OK" if r.ok else "FAIL"
            print(
                f"  request {r.index + 1}/{n} (finished {done}/{n})  {r.city!r}: "
                f"{r.latency_ms:8.2f} ms  {status}"
            )

    out.sort(key=lambda x: x.index)
    return out


def summarize(results: list[Result]) -> None:
    times = [r.latency_ms for r in results]
    times_sorted = sorted(times)
    oks = sum(1 for r in results if r.ok)
    n = len(results)

    avg = sum(times) / n if n else float("nan")
    p50 = percentile_linear(times_sorted, 50)
    p90 = percentile_linear(times_sorted, 90)
    p99 = percentile_linear(times_sorted, 99)

    print()
    print("--- Summary ---")
    print(f"  Total requests: {n}")
    print(f"  Successful:     {oks} ({100.0 * oks / n:.1f}%)" if n else "  Successful:     0")
    print(f"  Average:        {avg:.2f} ms")
    print(f"  p50:            {p50:.2f} ms")
    print(f"  p90:            {p90:.2f} ms")
    print(f"  p99:            {p99:.2f} ms")
    print(f"  Min / Max:      {min(times):.2f} ms / {max(times):.2f} ms" if times else "  Min / Max:      n/a")


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Load test Weather Proxy GET /api/weather/proxy (multi-city by default)"
    )
    parser.add_argument(
        "--url",
        default=None,
        help="Fixed full URL for every request (disables rotating cities)",
    )
    parser.add_argument(
        "--base-url",
        default="http://localhost:8080/api/weather/proxy",
        help="Proxy path without query string; city/units are added per request (default)",
    )
    parser.add_argument("--units", default="metric", help="units query param (default: metric)")
    parser.add_argument("-n", "--requests", type=int, default=100, help="Total requests (default: 100)")
    parser.add_argument("-c", "--concurrency", type=int, default=1, help="Parallel workers (default: 1)")
    parser.add_argument("--timeout", type=float, default=60.0, help="Per-request timeout seconds (default: 60)")

    args = parser.parse_args()
    if args.requests < 1:
        print("Error: -n must be >= 1", file=sys.stderr)
        return 2
    if args.concurrency < 1:
        print("Error: -c must be >= 1", file=sys.stderr)
        return 2

    if args.url:
        urls = [(i, "(fixed url)", args.url) for i in range(args.requests)]
        print(f"Load test: {args.requests} request(s), concurrency={args.concurrency} [single URL]")
        print(f"URL: {args.url}")
    else:
        cities = cities_for_run(args.requests)
        urls = [
            (i, cities[i], build_proxy_url(args.base_url, cities[i], args.units))
            for i in range(args.requests)
        ]
        unique_cities = len({c for _, c, _ in urls})
        print(f"Load test: {args.requests} request(s), concurrency={args.concurrency}")
        print(f"Base: {args.base_url}  units={args.units!r}  distinct locations this run: {unique_cities}")
    print()

    if args.concurrency == 1:
        results = run_sequential(urls, args.timeout)
    else:
        results = run_concurrent(urls, args.concurrency, args.timeout)

    summarize(results)
    return 0 if all(r.ok for r in results) else 1


if __name__ == "__main__":
    raise SystemExit(main())
