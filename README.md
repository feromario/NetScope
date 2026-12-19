<img width="1217" height="1056" alt="netsp(1)" src="https://github.com/user-attachments/assets/ad1ee3af-eec4-4744-ad87-9e72a1c3fd25" />

# NetScope

NetScope is a Chrome extension that analyzes the first ten Google search results and highlights potentially suspicious links. It combines a Manifest V3 browser extension with a local Java HTTP server that evaluates each URL and returns a risk score from 0 to 20.

> [!IMPORTANT]
> NetScope is a heuristic demonstration, not a malware detector or security guarantee. Its scores are based on URL length, keywords, and top-level domains. Always verify unfamiliar links independently.

## Features

- Scores up to ten HTTP(S) URLs from a Google search results page.
- Displays Low, Medium, or High Risk labels beside results.
- Shows the score and contributing URL signals in a tooltip and accessible label.
- Provides the three lowest-scoring URLs in the extension popup.
- Saves the scoring on/off preference and latest popup results with Chrome storage.
- Uses a fixed-size circular queue and a manually implemented Java min-heap.
- Accepts only valid HTTP(S) URLs with a host name.

## How It Works

1. A content script collects links from Google search result headings.
2. The links are sent to the extension's background service worker.
3. The service worker forwards up to ten URLs to the local Java server at `http://127.0.0.1:8766`.
4. The Java server validates, queues, and analyzes every URL.
5. The full result set is returned to the Google page and labeled with a score.
6. The server uses a min-heap to select the three lowest-scoring URLs for the popup.

## Risk Scoring

- **Low Risk:** 0-6
- **Medium Risk:** 7-13
- **High Risk:** 14-20

`HeapSort.java` does not mutate the server's complete scored-result list; it copies it into a min-heap and extracts the requested lowest scores.

## Requirements

- Windows
- A Java Development Kit (JDK) that provides `javac` and `java`
- Google Chrome or another Chromium-based browser

## Installation

### 1. Start the Java server

From the project directory, run:

```bat
ext_root\start-queue.bat
```

The server compiles `HeapSort.java` and `UrlQueueServer.java` into a temporary directory and listens at:

```text
http://127.0.0.1:8766
```

Keep this terminal open while using the extension. Press `Ctrl+C` to stop the server.

### 2. Load the Chrome extension

1. Open `chrome://extensions`.
2. Enable **Developer mode**.
3. Choose **Load unpacked**.
4. Select the `ext_root` directory inside this project.
5. Open the NetScope popup and confirm that scoring is enabled.

### 3. Analyze search results

1. Search on `https://www.google.com`.
2. NetScope adds a score box below each supported search result.
3. Open the NetScope extension popup to see the latest three lowest-scoring URLs.
4. Hover over a Google score box or read its accessible label to see the signals that contributed to the score.

## Local API

The Java server exposes these endpoints on `127.0.0.1:8766`.

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `POST` | `/urls` | Replace the queue with up to ten newline-separated HTTP(S) URLs |
| `GET` | `/analyze` | Validate and score every queued URL, then format all results |
| `GET` | `/top` | Return the three lowest-scoring URLs from the latest analysis |

`POST /urls` is a plain-text request. `GET /analyze` and `GET /top` return newline-separated plain-text results in this format:

```text
https://example.com/login | 8/20 | URL length +1, login +2, TLD .com +2
```

The server allows requests without an Origin header and requests originating from `chrome-extension://` origins.

## Running Tests

From the project directory:

```powershell
cd ext_root
javac HeapSort.java UrlQueueServer.java NetScopeTests.java
java NetScopeTests
```

The tests cover heap ordering and immutability, heap limit edge cases, URL length bands, URL validation, TLD scoring, maximum and mixed scores, and FIFO queue behavior.

## Project Structure

```text
NetScope/
|-- README.md
`-- ext_root/
    |-- manifest.json       Chrome Manifest V3 configuration
    |-- background.js        Extension/Java HTTP bridge
    |-- content.js           Google result discovery and score display
    |-- popup.html           Extension popup markup
    |-- popup.js            Popup toggle and lowest-score rendering
    |-- popup.css           Popup styling
    |-- results.css         Google result score-box styling
    |-- germ-off.png        Extension icon
    |-- HeapSort.java       Manual min-heap implementation
    |-- UrlQueueServer.java Local HTTP server, queue, and URL analyzer
    |-- NetScopeTests.java  Standalone Java tests
    `-- start-queue.bat     Windows Java build-and-start script
```

## Troubleshooting

### The result boxes show “Score unavailable”

- Confirm `start-queue.bat` is running and has not reported a compile error.
- Confirm the server is listening at `127.0.0.1:8766`.
- Reload the NetScope extension and the Google search page.

### Chrome cannot reach the Java server

- Confirm `host_permissions` includes `http://127.0.0.1:8766/*` in `manifest.json`.
- Check whether a firewall or security policy is blocking local loopback traffic.
- Run `ext_root\start-queue.bat` directly to verify that `javac` is on `PATH`.

### Google results are not detected

NetScope is designed for standard Google search result headings. Google layout or DOM changes can affect the selectors in `content.js`. Dynamic pages may take a moment to render; NetScope also observes DOM changes and schedules a delayed analysis.

## Limitations

- The extension is specific to Google pages matching `https://*.google.com/search*`.
- Scores are heuristic and do not identify whether a page is actually malicious.
- The in-memory queue and latest top results are lost when the Java server stops.
- The server is intended for loopback use and does not provide a durable database or authentication system.
- Keyword and TLD lists are demonstration data and may produce false positives or false negatives.
