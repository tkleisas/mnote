package dev.mnote.present.server

internal val PRESENTATION_WAITING_HTML: String =
    """
    <!doctype html>
    <html lang="en">
    <head>
      <meta charset="utf-8">
      <meta name="viewport" content="width=device-width, initial-scale=1">
      <meta http-equiv="refresh" content="2">
      <title>Waiting for approval</title>
      <style>
        html, body {
          margin: 0;
          height: 100%;
          background: #111;
          color: #eee;
          font-family: system-ui, -apple-system, "Segoe UI", sans-serif;
        }
        body { display: grid; place-items: center; text-align: center; padding: 24px; }
        h1 { font-size: 20px; font-weight: 600; margin: 0 0 8px; }
        p { color: #aaa; max-width: 520px; margin: 0; line-height: 1.5; }
      </style>
    </head>
    <body>
      <main>
        <h1>Waiting for approval on the tablet…</h1>
        <p>The presentation will open automatically after the tablet accepts this viewer.</p>
      </main>
    </body>
    </html>
    """.trimIndent()

internal val PRESENTATION_DENIED_HTML: String =
    """
    <!doctype html>
    <html lang="en">
    <head>
      <meta charset="utf-8">
      <meta name="viewport" content="width=device-width, initial-scale=1">
      <title>Presentation access denied</title>
      <style>
        html, body {
          margin: 0;
          height: 100%;
          background: #111;
          color: #eee;
          font-family: system-ui, -apple-system, "Segoe UI", sans-serif;
        }
        body { display: grid; place-items: center; text-align: center; padding: 24px; }
        h1 { font-size: 20px; font-weight: 600; margin: 0 0 8px; }
        p { color: #aaa; max-width: 520px; margin: 0; line-height: 1.5; }
      </style>
    </head>
    <body>
      <main>
        <h1>Presentation access denied</h1>
        <p>The tablet denied this viewer. Start a new presentation session to try again.</p>
      </main>
    </body>
    </html>
    """.trimIndent()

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
        #page, #preload {
          position: fixed;
          inset: 0;
          margin: auto;
          max-width: 100vw;
          max-height: 100vh;
          width: auto;
          height: auto;
          object-fit: contain;
          background: #fff;
          box-shadow: 0 12px 48px rgba(0, 0, 0, .45);
        }
        #page { z-index: 1; }
        #preload { z-index: 0; }
        #overlay {
          position: fixed;
          inset: 0;
          width: 100%;
          height: 100%;
          z-index: 2;
          pointer-events: none;
        }
        #screen {
          position: fixed;
          inset: 0;
          z-index: 4;
          display: none;
          pointer-events: none;
        }
        #screen.white { display: block; background: #fff; }
        #screen.black { display: block; background: #000; }
        #empty { position: relative; z-index: 3; color: #bbb; font-size: 15px; }
        #status {
          z-index: 3;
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
      <img id="preload" alt="" aria-hidden="true" hidden>
      <canvas id="overlay" aria-hidden="true"></canvas>
      <div id="screen" aria-hidden="true"></div>
      <div id="empty">Waiting for the tablet…</div>
      <div id="status"></div>
      <script>
        (() => {
          const path = location.pathname;
          const base = path.endsWith('/') ? path.slice(0, -1) : path;
          let currentImage = document.getElementById('page');
          let preloadImage = document.getElementById('preload');
          const empty = document.getElementById('empty');
          const status = document.getElementById('status');
          const overlay = document.getElementById('overlay');
          const drawing = overlay.getContext('2d');
          const screenLayer = document.getElementById('screen');
          const liveStrokes = new Map();
          let laser = null;
          let socket = null;
          let retry = 1000;
          let retryTimer;
          let statusTimer;
          let displayedPageId = null;
          let nextPageId = null;
          let preloadedPageId = null;
          let pendingPageId = null;
          let pendingTimer;

          function showStatus(text, sticky) {
            status.textContent = text;
            status.classList.add('show');
            clearTimeout(statusTimer);
            if (!sticky) {
              statusTimer = setTimeout(() => status.classList.remove('show'), 2500);
            }
          }

          function rgba(color, alpha) {
            const value = parseInt(color.slice(1), 16);
            const red = (value >> 16) & 255;
            const green = (value >> 8) & 255;
            const blue = value & 255;
            return 'rgba(' + red + ',' + green + ',' + blue + ',' + alpha + ')';
          }

          function resizeOverlay() {
            const ratio = window.devicePixelRatio || 1;
            overlay.width = Math.floor(window.innerWidth * ratio);
            overlay.height = Math.floor(window.innerHeight * ratio);
            drawing.setTransform(ratio, 0, 0, ratio, 0, 0);
            drawOverlay();
          }

          function drawOverlay() {
            drawing.clearRect(0, 0, window.innerWidth, window.innerHeight);
            if (currentImage.hidden) return;
            const rect = currentImage.getBoundingClientRect();
            if (rect.width === 0 || rect.height === 0) return;

            for (const stroke of liveStrokes.values()) {
              if (stroke.points.length === 0) continue;
              drawing.beginPath();
              const first = stroke.points[0];
              const firstX = rect.left + first.x * rect.width;
              const firstY = rect.top + first.y * rect.height;
              if (stroke.points.length === 1) {
                drawing.arc(firstX, firstY, Math.max(1, stroke.width * rect.width / 2), 0, Math.PI * 2);
                drawing.fillStyle = rgba(stroke.color, stroke.alpha);
                drawing.fill();
                continue;
              }
              drawing.moveTo(firstX, firstY);
              for (let index = 1; index < stroke.points.length; index += 1) {
                const point = stroke.points[index];
                drawing.lineTo(rect.left + point.x * rect.width, rect.top + point.y * rect.height);
              }
              drawing.strokeStyle = rgba(stroke.color, stroke.alpha);
              drawing.lineWidth = Math.max(1, stroke.width * rect.width);
              drawing.lineCap = 'round';
              drawing.lineJoin = 'round';
              drawing.stroke();
            }

            if (laser !== null) {
              drawing.beginPath();
              drawing.arc(
                rect.left + laser.x * rect.width,
                rect.top + laser.y * rect.height,
                11,
                0,
                Math.PI * 2
              );
              drawing.fillStyle = 'rgba(255, 40, 40, 0.92)';
              drawing.shadowColor = 'rgba(255, 40, 40, 0.92)';
              drawing.shadowBlur = 18;
              drawing.fill();
              drawing.shadowBlur = 0;
            }
          }

          function clearOverlay() {
            liveStrokes.clear();
            laser = null;
            drawOverlay();
          }

          function setScreen(mode) {
            screenLayer.classList.remove('white', 'black');
            if (mode === 'white' || mode === 'black') {
              screenLayer.classList.add(mode);
            }
          }

          function handleInk(stroke) {
            if (stroke.phase === 'start') {
              liveStrokes.set(stroke.id, {
                points: [{ x: stroke.x, y: stroke.y }],
                color: stroke.color,
                width: stroke.width,
                alpha: stroke.alpha
              });
            } else {
              const live = liveStrokes.get(stroke.id);
              if (live) {
                if (stroke.phase === 'move' || stroke.phase === 'end') {
                  live.points.push({ x: stroke.x, y: stroke.y });
                } else if (stroke.phase === 'cancel') {
                  liveStrokes.delete(stroke.id);
                }
              }
            }
            drawOverlay();
          }

          function handleLaser(message) {
            laser = message.visible ? { x: message.x, y: message.y } : null;
            drawOverlay();
          }

          function loadCurrentSnapshot() {
            currentImage.src = base + '/snapshot.webp?t=' + Date.now();
          }

          function preloadNextPage() {
            if (nextPageId === null || nextPageId === displayedPageId) {
              preloadedPageId = null;
              preloadImage.hidden = true;
              return;
            }
            preloadedPageId = nextPageId;
            preloadImage.hidden = true;
            preloadImage.style.zIndex = '0';
            preloadImage.src = base + '/next.webp?page=' +
              encodeURIComponent(nextPageId) + '&t=' + Date.now();
          }

          function swapToPreloaded() {
            const pageId = preloadedPageId;
            if (pageId === null ||
              !preloadImage.complete ||
              preloadImage.naturalWidth === 0) {
              return false;
            }
            const previous = currentImage;
            currentImage = preloadImage;
            preloadImage = previous;
            currentImage.hidden = false;
            currentImage.style.zIndex = '1';
            preloadImage.hidden = true;
            preloadImage.style.zIndex = '0';
            displayedPageId = pageId;
            preloadedPageId = null;
            pendingPageId = null;
            clearTimeout(pendingTimer);
            empty.hidden = true;
            clearOverlay();
            drawOverlay();
            preloadNextPage();
            return true;
          }

          function handlePage(message) {
            nextPageId = typeof message.nextId === 'string' ? message.nextId : null;
            const incoming = typeof message.currentId === 'string' ? message.currentId : null;
            if (incoming === null) return;
            if (displayedPageId === null || incoming === displayedPageId) {
              displayedPageId = incoming;
              preloadNextPage();
              return;
            }

            if (preloadedPageId === incoming) {
              if (swapToPreloaded()) return;
              pendingPageId = incoming;
              clearTimeout(pendingTimer);
              pendingTimer = setTimeout(() => {
                if (pendingPageId !== incoming) return;
                pendingPageId = null;
                displayedPageId = incoming;
                loadCurrentSnapshot();
                preloadNextPage();
              }, 600);
              return;
            }

            pendingPageId = null;
            displayedPageId = incoming;
            loadCurrentSnapshot();
            preloadNextPage();
          }

          function handleImageLoad(event) {
            if (event.target === currentImage) {
              currentImage.hidden = false;
              empty.hidden = true;
              clearOverlay();
              drawOverlay();
            } else if (event.target === preloadImage &&
              pendingPageId !== null &&
              preloadedPageId === pendingPageId) {
              swapToPreloaded();
            }
          }

          function handleImageError(event) {
            if (event.target === preloadImage) {
              preloadedPageId = null;
            } else if (event.target === currentImage) {
              empty.hidden = false;
              empty.textContent = 'Waiting for the tablet…';
            }
          }

          function scheduleReconnect() {
            clearTimeout(retryTimer);
            retryTimer = setTimeout(connect, retry);
            retry = Math.min(retry * 2, 10000);
          }

          function connect() {
            if (socket !== null &&
              (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CONNECTING)) {
              return;
            }
            clearTimeout(retryTimer);
            const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:';
            socket = new WebSocket(protocol + '//' + location.host + base + '/ws');
            socket.onopen = () => {
              retry = 1000;
              setScreen('content');
              showStatus('Connected');
              loadCurrentSnapshot();
            };
            socket.onmessage = (event) => {
              try {
                const message = JSON.parse(event.data);
                if (message.type === 'refresh') {
                  loadCurrentSnapshot();
                } else if (message.type === 'page') {
                  handlePage(message);
                } else if (message.type === 'ink') {
                  handleInk(message.stroke);
                } else if (message.type === 'laser') {
                  handleLaser(message);
                } else if (message.type === 'screen') {
                  setScreen(message.mode);
                }
              } catch (error) {
                // Ignore malformed or future messages.
              }
            };
            socket.onclose = () => {
              socket = null;
              clearTimeout(pendingTimer);
              pendingPageId = null;
              preloadedPageId = null;
              clearOverlay();
              setScreen('content');
              showStatus('Reconnecting…', true);
              scheduleReconnect();
            };
            socket.onerror = () => {
              if (socket !== null) socket.close();
            };
          }

          currentImage.addEventListener('load', handleImageLoad);
          preloadImage.addEventListener('load', handleImageLoad);
          currentImage.addEventListener('error', handleImageError);
          preloadImage.addEventListener('error', handleImageError);
          window.addEventListener('resize', resizeOverlay);
          window.addEventListener('online', connect);
          window.addEventListener('offline', () => {
            if (socket !== null) socket.close();
            showStatus('Offline', true);
          });
          resizeOverlay();
          connect();
        })();
      </script>
    </body>
    </html>
    """.trimIndent()
