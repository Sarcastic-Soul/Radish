package com.radish.http;

public class DashboardUI {
    public static final String HTML = """
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Radish Server Dashboard</title>
    <link href="https://fonts.googleapis.com/css2?family=Outfit:wght@300;400;500;600;700&display=swap" rel="stylesheet">
    <style>
        :root {
            --bg-color: #0b0f19;
            --panel-bg: rgba(25, 30, 44, 0.7);
            --panel-border: rgba(255, 255, 255, 0.08);
            --text-main: #f1f5f9;
            --text-muted: #94a3b8;
            --accent: #e11d48; /* Radish Red */
            --accent-glow: rgba(225, 29, 72, 0.4);
            --success: #10b981;
        }
        body {
            margin: 0;
            font-family: 'Outfit', sans-serif;
            background: var(--bg-color);
            background-image: 
                radial-gradient(circle at 15% 50%, rgba(225, 29, 72, 0.08), transparent 25%),
                radial-gradient(circle at 85% 30%, rgba(139, 92, 246, 0.08), transparent 25%);
            color: var(--text-main);
            min-height: 100vh;
            display: flex;
            flex-direction: column;
        }
        * { box-sizing: border-box; }
        
        .container {
            max-width: 1200px;
            margin: 0 auto;
            padding: 2rem;
            width: 100%;
        }

        header {
            display: flex;
            justify-content: space-between;
            align-items: center;
            margin-bottom: 2rem;
            padding-bottom: 1rem;
            border-bottom: 1px solid var(--panel-border);
        }

        .brand {
            display: flex;
            align-items: center;
            gap: 1rem;
        }

        .brand h1 {
            margin: 0;
            font-size: 1.75rem;
            font-weight: 600;
            background: linear-gradient(135deg, #fb7185, #e11d48);
            -webkit-background-clip: text;
            -webkit-text-fill-color: transparent;
        }

        .status {
            display: flex;
            align-items: center;
            gap: 0.5rem;
            font-size: 0.9rem;
            color: var(--success);
            background: rgba(16, 185, 129, 0.1);
            padding: 0.4rem 1rem;
            border-radius: 20px;
            border: 1px solid rgba(16, 185, 129, 0.2);
            transition: all 0.3s;
        }
        .status .dot {
            width: 8px;
            height: 8px;
            background: var(--success);
            border-radius: 50%;
            box-shadow: 0 0 8px var(--success);
            animation: pulse 2s infinite;
        }

        @keyframes pulse {
            0% { opacity: 1; box-shadow: 0 0 0 0 rgba(16,185,129, 0.4); }
            70% { opacity: 0.5; box-shadow: 0 0 0 6px rgba(16,185,129, 0); }
            100% { opacity: 1; box-shadow: 0 0 0 0 rgba(16,185,129, 0); }
        }

        .grid {
            display: grid;
            grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
            gap: 1.5rem;
            margin-bottom: 2rem;
        }

        .card {
            background: var(--panel-bg);
            border: 1px solid var(--panel-border);
            border-radius: 16px;
            padding: 1.5rem;
            backdrop-filter: blur(12px);
            box-shadow: 0 8px 32px rgba(0, 0, 0, 0.2);
            transition: transform 0.2s, box-shadow 0.2s;
        }
        .card:hover {
            transform: translateY(-2px);
            box-shadow: 0 12px 40px rgba(0, 0, 0, 0.3);
            border-color: rgba(255,255,255,0.15);
        }

        .card h3 {
            margin: 0 0 0.5rem 0;
            font-size: 0.9rem;
            color: var(--text-muted);
            font-weight: 500;
            text-transform: uppercase;
            letter-spacing: 0.5px;
        }

        .card .value {
            font-size: 2.2rem;
            font-weight: 700;
            margin: 0;
            color: #fff;
        }

        .card .sub {
            font-size: 0.85rem;
            color: var(--text-muted);
            margin-top: 0.5rem;
        }

        .panel {
            background: var(--panel-bg);
            border: 1px solid var(--panel-border);
            border-radius: 16px;
            backdrop-filter: blur(12px);
            box-shadow: 0 8px 32px rgba(0, 0, 0, 0.2);
            overflow: hidden;
            display: flex;
            flex-direction: column;
            min-height: 400px;
        }

        .panel-header {
            padding: 1.25rem 1.5rem;
            border-bottom: 1px solid var(--panel-border);
            display: flex;
            justify-content: space-between;
            align-items: center;
        }

        .panel-header h2 {
            margin: 0;
            font-size: 1.2rem;
            font-weight: 600;
        }

        table {
            width: 100%;
            border-collapse: collapse;
        }

        th, td {
            padding: 1rem 1.5rem;
            text-align: left;
            border-bottom: 1px solid rgba(255,255,255,0.05);
        }

        th {
            color: var(--text-muted);
            font-size: 0.85rem;
            font-weight: 500;
            text-transform: uppercase;
            letter-spacing: 0.5px;
            background: rgba(0,0,0,0.2);
        }

        td {
            font-size: 0.95rem;
        }

        tr:last-child td {
            border-bottom: none;
        }

        tr:hover td {
            background: rgba(255,255,255,0.02);
        }
        
        .key-badge {
            background: rgba(225, 29, 72, 0.15);
            color: #fb7185;
            padding: 0.3rem 0.8rem;
            border-radius: 6px;
            font-family: monospace;
            font-size: 0.95rem;
            border: 1px solid rgba(225, 29, 72, 0.3);
            display: inline-block;
        }
        
        .empty-state {
            text-align: center;
            padding: 4rem;
            color: var(--text-muted);
            font-size: 1.1rem;
        }
    </style>
</head>
<body>
    <div class="container">
        <header>
            <div class="brand">
                <svg width="36" height="36" viewBox="0 0 24 24" fill="none" stroke="url(#radish-grad)" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                    <defs>
                        <linearGradient id="radish-grad" x1="0%" y1="0%" x2="100%" y2="100%">
                            <stop offset="0%" stop-color="#fb7185" />
                            <stop offset="100%" stop-color="#e11d48" />
                        </linearGradient>
                    </defs>
                    <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"></path>
                    <circle cx="12" cy="12" r="3" fill="#fb7185" opacity="0.5"/>
                </svg>
                <h1>Radish Dashboard</h1>
            </div>
            <div class="status" id="conn-status">
                <div class="dot"></div>
                Live Updates
            </div>
        </header>

        <div class="grid">
            <div class="card">
                <h3>Uptime</h3>
                <div class="value" id="val-uptime">-</div>
                <div class="sub">Version <span id="val-version">-</span></div>
            </div>
            <div class="card">
                <h3>Memory Used</h3>
                <div class="value" id="val-memory">-</div>
                <div class="sub" id="val-memory-sub">Total: -</div>
            </div>
            <div class="card">
                <h3>Total Commands</h3>
                <div class="value" id="val-commands">-</div>
                <div class="sub">Processed since boot</div>
            </div>
            <div class="card">
                <h3>Connected Clients</h3>
                <div class="value" id="val-clients">-</div>
                <div class="sub">Active TCP connections</div>
            </div>
        </div>

        <div class="panel">
            <div class="panel-header">
                <h2>Keyspace (DB0)</h2>
                <div style="color: var(--text-muted); font-size: 0.95rem;">
                    Total Keys: <strong style="color: #fff;" id="val-keys-count">-</strong>
                </div>
            </div>
            <div style="overflow-x: auto;">
                <table>
                    <thead>
                        <tr>
                            <th style="width: 80px">#</th>
                            <th>Key Name</th>
                            <th>Status</th>
                        </tr>
                    </thead>
                    <tbody id="keys-tbody">
                        <tr><td colspan="3" class="empty-state">Loading data...</td></tr>
                    </tbody>
                </table>
            </div>
        </div>
    </div>

    <script>
        function formatUptime(seconds) {
            if (!seconds || isNaN(seconds)) return "0s";
            const h = Math.floor(seconds / 3600);
            const m = Math.floor((seconds % 3600) / 60);
            const s = seconds % 60;
            if (h > 0) return `${h}h ${m}m`;
            if (m > 0) return `${m}m ${s}s`;
            return `${s}s`;
        }

        async function fetchData() {
            try {
                // Fetch all endpoints in parallel
                const [statsRes, memoryRes, clientsRes, keysRes] = await Promise.all([
                    fetch('/stats').then(r => r.json()),
                    fetch('/memory').then(r => r.json()),
                    fetch('/clients').then(r => r.json()),
                    fetch('/keys').then(r => r.json())
                ]);

                // Update Stats
                document.getElementById('val-uptime').innerText = formatUptime(parseInt(statsRes.uptime_in_seconds));
                document.getElementById('val-version').innerText = statsRes.radish_version || '3.0.0';
                document.getElementById('val-commands').innerText = parseInt(statsRes.total_commands_processed).toLocaleString();
                
                // Update Memory
                document.getElementById('val-memory').innerText = statsRes.used_memory_human;
                const totalMb = (memoryRes.total_bytes / (1024*1024)).toFixed(1);
                document.getElementById('val-memory-sub').innerText = `Allocated: ${totalMb} MB`;

                // Update Clients
                document.getElementById('val-clients').innerText = clientsRes.active_clients;

                // Update Keys
                document.getElementById('val-keys-count').innerText = keysRes.count.toLocaleString();
                
                const tbody = document.getElementById('keys-tbody');
                if (keysRes.count === 0) {
                    tbody.innerHTML = '<tr><td colspan="3" class="empty-state">Database is empty. Connect via redis-cli to add keys.</td></tr>';
                } else {
                    let html = '';
                    const displayKeys = keysRes.keys.slice(0, 100); // limit to 100 in UI
                    displayKeys.forEach((key, idx) => {
                        html += `
                            <tr>
                                <td style="color: var(--text-muted)">${idx + 1}</td>
                                <td><span class="key-badge">${key}</span></td>
                                <td style="color: var(--text-muted); font-size: 0.85rem;">managed</td>
                            </tr>
                        `;
                    });
                    if (keysRes.count > 100) {
                        html += `<tr><td colspan="3" style="text-align:center; color: var(--text-muted); font-size: 0.95rem; padding: 2rem;">... and ${keysRes.count - 100} more keys</td></tr>`;
                    }
                    tbody.innerHTML = html;
                }
                
                document.getElementById('conn-status').style.color = 'var(--success)';
                document.getElementById('conn-status').style.background = 'rgba(16, 185, 129, 0.1)';
                document.getElementById('conn-status').style.borderColor = 'rgba(16, 185, 129, 0.2)';
                document.getElementById('conn-status').innerHTML = '<div class="dot"></div> Live Updates';
            } catch (err) {
                console.error("Dashboard fetch error", err);
                document.getElementById('conn-status').style.color = 'var(--accent)';
                document.getElementById('conn-status').style.background = 'rgba(225, 29, 72, 0.1)';
                document.getElementById('conn-status').style.borderColor = 'rgba(225, 29, 72, 0.2)';
                document.getElementById('conn-status').innerHTML = '<div class="dot" style="background: var(--accent); box-shadow: 0 0 8px var(--accent); animation: none;"></div> Offline';
            }
        }

        // Initial fetch
        fetchData();
        // Poll every 2 seconds
        setInterval(fetchData, 2000);
    </script>
</body>
</html>
""";
}
