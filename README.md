# WeatherProxy-AWS

Spring Boot app that **POST**s weather requests to an AWS API Gateway endpoint, unwraps the Lambda proxy **envelope** (`statusCode` / `body`), and exposes both a **browser UI** and a JSON API.

## What This Service Does

- **Web UI** at `/` — form for city and units (metric or imperial), human-readable weather card
- **JSON API** at `GET /api/weather/proxy` — same lookup via query params; `data` is the unwrapped weather object from the upstream `body` string
- Upstream: **HTTP POST** with JSON `{"city":"…","units":"…"}` to `weather.api-gateway-url`
- Parses responses shaped like:

```json
{
  "statusCode": 200,
  "headers": { "Content-Type": "application/json" },
  "body": "{\"city\":\"London\",\"temperature\":11.75,...}"
}
```

## Tech Stack

- Java 17
- Spring Boot 3
- Thymeleaf (HTML UI)
- Maven

## Project Structure

- `src/main/java/com/weatherproxy/controller` — REST API + page controller
- `src/main/java/com/weatherproxy/service` — POST client and envelope unwrapping
- `src/main/java/com/weatherproxy/dto` — API wrapper record
- `src/main/java/com/weatherproxy/config` — `RestClient` bean
- `src/main/resources/templates` — Thymeleaf templates
- `src/main/resources/application.properties` — app configuration
- `scripts/load_test_weather.py` — optional HTTP load / latency script (Python 3)

## Prerequisites

- JDK 17 installed
- Maven installed and available in PATH

Verify versions:

```bash
java -version
mvn -version
```

## Configuration

Default properties in `src/main/resources/application.properties`:

```properties
spring.application.name=WeatherProxy-AWS
server.port=8080
weather.api-gateway-url=https://hrsipnb26d.execute-api.us-east-2.amazonaws.com/WeatherPOSTTest/
```

You can override values at runtime:

```bash
mvn spring-boot:run "-Dspring-boot.run.arguments=--server.port=9090 --weather.api-gateway-url=https://your-api-gateway-url/WeatherPOSTTest/"
```

## Running the App

From the project root:

```bash
mvn spring-boot:run
```

Then open:

- **UI:** [http://localhost:8080](http://localhost:8080)
- **JSON:** [http://localhost:8080/api/weather/proxy?city=London&units=metric](http://localhost:8080/api/weather/proxy?city=London&units=metric)

## API Usage

### JSON endpoint

`GET /api/weather/proxy`

#### Query params

- `city` (optional, default: `London`)
- `units` (optional, default: `metric`; use `imperial` for °F / mph)

#### Example

```bash
curl "http://localhost:8080/api/weather/proxy?city=London&units=metric"
```

#### Example success response

Upstream fields (e.g. `temperature`, `feelsLike`, `humidity`, `weather`, `description`, `windSpeed`) appear inside `data`:

```json
{
  "status": "SUCCESS",
  "timestamp": "2026-03-31T12:34:56.789Z",
  "source": "AWS API Gateway",
  "data": {
    "city": "London",
    "country": "GB",
    "temperature": 11.75,
    "feelsLike": 11.1,
    "humidity": 81,
    "weather": "Clouds",
    "description": "few clouds",
    "windSpeed": 1.54,
    "units": "metric"
  }
}
```

#### Example error response

If the upstream call fails, this service returns HTTP `502 Bad Gateway` with an error wrapper.

## Running Tests

```bash
mvn test
```

Run the full verification profile (**unit tests + JaCoCo report + coverage gate**):

```bash
mvn verify
```

After `mvn verify`, open the HTML report:

- `target/site/jacoco/index.html`

### Coverage policy

- **JaCoCo** runs on `mvn verify` and enforces **at least 80% line coverage** on the project bundle (instruction-based ratio maps to JaCoCo’s `LINE` counter `COVEREDRATIO`).
- `WeatherProxyAwsApplication` (the `main` entrypoint only) is **excluded** from coverage so the metric reflects application logic, not the bootstrap class.

### What the tests cover

| Test class | Focus |
|------------|--------|
| `WeatherProxyControllerTest` | `GET /api/weather/proxy` — HTTP 200 with wrapped `SUCCESS` payload, HTTP 502 when the service throws |
| `WeatherPageControllerTest` | `GET /` — Thymeleaf page renders weather data and shows an error banner when the service fails |
| `ApiGatewayWeatherServiceTest` | POST to upstream; unwrap string or JSON `body`; `body` null / missing; non-numeric `statusCode`; non-200 `statusCode`; empty `{}` envelope; invalid JSON in string `body` |
| `RestClientConfigTest` | `RestClient` bean is created with Spring’s `RestClientAutoConfiguration` |
| `ProxyResponseTest` | Jackson JSON round-trip for `ProxyResponse` (including `Instant`) |
| `WeatherProxyAwsApplicationTests` | Full Spring context starts |

Tests use `MockRestServiceServer` for HTTP and standalone `MockMvc` (no Mockito `@MockBean`) so they run cleanly on newer JDKs as well as Java 17.

## Load testing

`scripts/load_test_weather.py` sends **GET** requests to `/api/weather/proxy`, prints **per-request latency** (and city name when using multi-city mode), then **average**, **p50**, **p90**, and **p99** (linear interpolation), plus min/max and success rate. Uses only the Python standard library (`urllib`).

**Default behavior:** **100** requests, each with a **different city** from a built-in list of worldwide locations (URL-encoded for names with spaces). Override with `-n` / `--requests`.

Requires **Python 3**. From the project root (with the app running in another terminal):

```bash
mvn spring-boot:run
# elsewhere:
python scripts/load_test_weather.py
python scripts/load_test_weather.py -c 10
python scripts/load_test_weather.py --url "http://localhost:8080/api/weather/proxy?city=Paris&units=metric"
```

On Windows, if `python` is not on PATH, try `py -3.12 scripts/load_test_weather.py ...`.

Options: `-n` total requests, `-c` concurrency, `--base-url` proxy path without query (default `http://localhost:8080/api/weather/proxy`), `--units` (default `metric`), `--url` fixed full URL for every request (disables city rotation), `--timeout` seconds per request (default 60).

## Notes

- The **browser** hits `/`, which calls the same service as `/api/weather/proxy`.
- If upstream returns a non-200 `statusCode` in the envelope, the service treats it as an error.
- The Thymeleaf template reads weather fields with bracket syntax (e.g. `weather['city']`) so maps without every optional key still render safely.
