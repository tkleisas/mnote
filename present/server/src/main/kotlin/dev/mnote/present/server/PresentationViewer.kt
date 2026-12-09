package dev.mnote.present.server

internal val PRESENTATION_VIEWER_HTML: String =
    """
    <!doctype html>
    <html lang="en">
    <head>
      <meta charset="utf-8">
      <meta name="viewport" content="width=device-width, initial-scale=1">
      <title>mnote presentation</title>
      <style>
        :root { color-scheme: dark; }
        * { box-sizing: border-box; }
        html, body { margin: 0; height: 100%; overflow: hidden; background: #111; }
        body {
          display: flex;
          align-items: center;
          justify-content: center;
          font-family: system-ui, -apple-system, "Segoe UI", sans-serif;
        }
        #page {
          max-width: 100vw;
          max-height: 100vh;
          width: auto;
          height: auto;
          object-fit: contain;
          background: #fff;
          box-shadow: 0 12px 48px rgba(0, 0, 0, .45);
        }
        #empty { color: #bbb; font-size: 15px; }
        #status {
          position: fixed;
          left: 50%;
          bottom: 16px;
          transform: translateX(-50%);
          padding: 6px 12px;
          border-radius: 999px;
          background: rgba(0, 0, 0, .65);
          color: #eee;
          font-size: 13px;
          opacity: 0;
          transition: opacity .2s;
          pointer-events: none;
        }
        #status.show { opacity: 1; }
      </style>
    </head>
    <body>
      <img id="page" alt="Current notebook page" hidden>
      <div id="empty">Waiting for the tablet…</div>
      <div id="status"></div>
      <script>
        (() => {
          const path = location.pathname;
          const base = path.endsWith('/') ? path.slice(0, -1) : path;
          const image = document.getElementById('page');
          const empty = document.getElementById('empty');
          const status = document.getElementById('status');
          let socket;
          let retry = 1000;
          let retryTimer;
          let statusTimer;

          function showStatus(text) {
            status.textContent = text;
            status.classList.add('show');
            clearTimeout(statusTimer);
            statusTimer = setTimeout(() => status.classList.remove('show'), 2500);
          }

          function loadSnapshot() {
            image.src = base + '/snapshot.webp?t=' + Date.now();
          }

          function scheduleReconnect() {
            clearTimeout(retryTimer);
            retryTimer = setTimeout(connect, retry);
            retry = Math.min(retry * 2, 10000);
          }

          function connect() {
            clearTimeout(retryTimer);
            const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:';
            socket = new WebSocket(protocol + '//' + location.host + base + '/ws');
            socket.onopen = () => {
              retry = 1000;
              showStatus('Connected');
              loadSnapshot();
            };
            socket.onmessage = (event) => {
              try {
                const message = JSON.parse(event.data);
                if (message.type === 'refresh') loadSnapshot();
              } catch (error) {
                // Ignore malformed or future messages.
              }
            };
            socket.onclose = () => {
              showStatus('Reconnecting…');
              scheduleReconnect();
            };
            socket.onerror = () => socket.close();
          }

          image.addEventListener('load', () => {
            image.hidden = false;
            empty.hidden = true;
          });
          image.addEventListener('error', () => {
            empty.hidden = false;
            empty.textContent = 'Waiting for the tablet…';
          });
          window.addEventListener('online', connect);
          connect();
        })();
      </script>
    </body>
    </html>
    """.trimIndent()
