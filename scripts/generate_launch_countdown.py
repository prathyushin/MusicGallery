#!/usr/bin/env python3
"""
Generates a cinematic Doomsday-style Liquid Glass animated SVG countdown banner
for the Music Gallery launch on 22 Dec 2026 at 10:00 AM IST (UTC+05:30).
"""
from datetime import datetime, timezone, timedelta
from pathlib import Path

IST = timezone(timedelta(hours=5, minutes=30))
LAUNCH_DT = datetime(2026, 12, 22, 10, 0, 0, tzinfo=IST)


def build_svg(now: datetime) -> str:
    delta = LAUNCH_DT - now
    total_seconds = int(delta.total_seconds())
    launched = total_seconds <= 0

    if launched:
        days, hours, minutes = 0, 0, 0
        status_label = "LIVE NOW · v6.1 LIQUID GLASS RELEASED"
        dot_color = "#3DDC84"
        progress_pct = 100.0
    else:
        days = total_seconds // 86400
        hours = (total_seconds % 86400) // 3600
        minutes = (total_seconds % 3600) // 60
        status_label = "LAUNCH COUNTDOWN · 22 DEC 2026 · 10:00 AM IST"
        dot_color = "#FF6D04"
        # 72-hour final countdown window for visual progress bar
        window = 72 * 3600
        progress_pct = max(6.0, min(98.0, (1.0 - (total_seconds / window)) * 100.0))

    bar_width = int(680 * (progress_pct / 100.0))
    d_str = f"{days:02d}"
    h_str = f"{hours:02d}"
    m_str = f"{minutes:02d}"
    updated_str = now.astimezone(IST).strftime("%d %b %Y · %I:%M %p IST")

    center_digits = (
        """
    <text x="420" y="136" text-anchor="middle" font-family="'SF Mono', 'JetBrains Mono', 'Fira Code', monospace"
          font-size="42" font-weight="800" letter-spacing="6" fill="url(#digitGrad)">LAUNCHED</text>
    <text x="420" y="164" text-anchor="middle" font-family="-apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif"
          font-size="12" font-weight="600" letter-spacing="3" fill="#64DBE8">MUSIC GALLERY IS NOW LIVE ON GITHUB RELEASES</text>
        """
        if launched
        else f"""
    <!-- DAYS -->
    <g transform="translate(150, 74)">
      <rect x="0" y="0" width="144" height="84" rx="18" fill="#0B1E30" fill-opacity="0.78" stroke="#64DBE8" stroke-opacity="0.28" stroke-width="1.2"/>
      <text x="72" y="54" text-anchor="middle" font-family="'SF Mono', 'JetBrains Mono', 'Fira Code', monospace"
            font-size="46" font-weight="800" fill="url(#digitGrad)">{d_str}</text>
      <text x="72" y="74" text-anchor="middle" font-family="-apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif"
            font-size="10" font-weight="700" letter-spacing="3" fill="#8FB3CC">DAYS</text>
    </g>

    <!-- COLON 1 -->
    <text x="322" y="128" text-anchor="middle" font-family="'SF Mono', monospace" font-size="38" font-weight="700" fill="#64DBE8">
      :
      <animate attributeName="opacity" values="1;0.2;1" dur="1.4s" repeatCount="indefinite"/>
    </text>

    <!-- HOURS -->
    <g transform="translate(348, 74)">
      <rect x="0" y="0" width="144" height="84" rx="18" fill="#0B1E30" fill-opacity="0.78" stroke="#3781FC" stroke-opacity="0.34" stroke-width="1.2"/>
      <text x="72" y="54" text-anchor="middle" font-family="'SF Mono', 'JetBrains Mono', 'Fira Code', monospace"
            font-size="46" font-weight="800" fill="url(#digitGrad)">{h_str}</text>
      <text x="72" y="74" text-anchor="middle" font-family="-apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif"
            font-size="10" font-weight="700" letter-spacing="3" fill="#8FB3CC">HOURS</text>
    </g>

    <!-- COLON 2 -->
    <text x="520" y="128" text-anchor="middle" font-family="'SF Mono', monospace" font-size="38" font-weight="700" fill="#64DBE8">
      :
      <animate attributeName="opacity" values="1;0.2;1" dur="1.4s" repeatCount="indefinite"/>
    </text>

    <!-- MINUTES -->
    <g transform="translate(546, 74)">
      <rect x="0" y="0" width="144" height="84" rx="18" fill="#0B1E30" fill-opacity="0.78" stroke="#64DBE8" stroke-opacity="0.28" stroke-width="1.2"/>
      <text x="72" y="54" text-anchor="middle" font-family="'SF Mono', 'JetBrains Mono', 'Fira Code', monospace"
            font-size="46" font-weight="800" fill="url(#digitGrad)">{m_str}</text>
      <text x="72" y="74" text-anchor="middle" font-family="-apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif"
            font-size="10" font-weight="700" letter-spacing="3" fill="#8FB3CC">MINUTES</text>
    </g>
        """
    )

    return f"""<svg xmlns="http://www.w3.org/2000/svg" width="840" height="220" viewBox="0 0 840 220" role="img" aria-label="Music Gallery Launch Countdown — 22 Dec 2026 10:00 AM IST">
  <defs>
    <linearGradient id="bgGrad" x1="0%" y1="0%" x2="100%" y2="100%">
      <stop offset="0%" stop-color="#04141E"/>
      <stop offset="50%" stop-color="#081C2F"/>
      <stop offset="100%" stop-color="#04101A"/>
    </linearGradient>
    <radialGradient id="auraLeft" cx="18%" cy="22%" r="48%">
      <stop offset="0%" stop-color="#3781FC" stop-opacity="0.34"/>
      <stop offset="100%" stop-color="#3781FC" stop-opacity="0"/>
    </radialGradient>
    <radialGradient id="auraRight" cx="84%" cy="78%" r="45%">
      <stop offset="0%" stop-color="#64DBE8" stop-opacity="0.26"/>
      <stop offset="100%" stop-color="#64DBE8" stop-opacity="0"/>
    </radialGradient>
    <linearGradient id="digitGrad" x1="0%" y1="0%" x2="0%" y2="100%">
      <stop offset="0%" stop-color="#FFFFFF"/>
      <stop offset="100%" stop-color="#B8E7F5"/>
    </linearGradient>
    <linearGradient id="barGrad" x1="0%" y1="0%" x2="100%" y2="0%">
      <stop offset="0%" stop-color="#3781FC"/>
      <stop offset="55%" stop-color="#64DBE8"/>
      <stop offset="100%" stop-color="#FF6D04"/>
    </linearGradient>
    <linearGradient id="sheenGrad" x1="0%" y1="0%" x2="100%" y2="0%">
      <stop offset="0%" stop-color="#FFFFFF" stop-opacity="0"/>
      <stop offset="50%" stop-color="#FFFFFF" stop-opacity="0.10"/>
      <stop offset="100%" stop-color="#FFFFFF" stop-opacity="0"/>
    </linearGradient>
    <clipPath id="cardClip">
      <rect x="2" y="2" width="836" height="216" rx="24"/>
    </clipPath>
  </defs>

  <g clip-path="url(#cardClip)">
    <rect x="2" y="2" width="836" height="216" rx="24" fill="url(#bgGrad)"/>
    <rect x="2" y="2" width="836" height="216" rx="24" fill="url(#auraLeft)"/>
    <rect x="2" y="2" width="836" height="216" rx="24" fill="url(#auraRight)"/>

    <!-- Subtle sweeping Liquid Glass specular sheen -->
    <rect x="-240" y="0" width="220" height="220" fill="url(#sheenGrad)" transform="skewX(-18)">
      <animate attributeName="x" values="-260;1100" dur="6.5s" repeatCount="indefinite"/>
    </rect>

    <!-- Header status pill -->
    <g transform="translate(420, 38)">
      <circle cx="-186" cy="-4" r="4.5" fill="{dot_color}">
        <animate attributeName="opacity" values="1;0.35;1" dur="1.6s" repeatCount="indefinite"/>
      </circle>
      <text x="6" y="0" text-anchor="middle" font-family="-apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif"
            font-size="11.5" font-weight="700" letter-spacing="3.2" fill="#E2F1FA">{status_label}</text>
    </g>

    {center_digits}

    <!-- Progress track toward launch -->
    <rect x="80" y="178" width="680" height="5" rx="2.5" fill="#FFFFFF" fill-opacity="0.10"/>
    <rect x="80" y="178" width="{bar_width}" height="5" rx="2.5" fill="url(#barGrad)"/>

    <!-- Footer sync timestamp -->
    <text x="420" y="202" text-anchor="middle" font-family="-apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif"
          font-size="10" font-weight="500" letter-spacing="1.4" fill="#6D8CA3">MUSIC GALLERY · PRE-CHRISTMAS DROP · SYNCED {updated_str}</text>
  </g>

  <!-- Crisp Liquid Glass outer rim -->
  <rect x="2" y="2" width="836" height="216" rx="24" fill="none" stroke="#64DBE8" stroke-opacity="0.28" stroke-width="1.2"/>
</svg>
"""


def main() -> None:
    repo_root = Path(__file__).resolve().parent.parent
    out = repo_root / "assets" / "launch-countdown.svg"
    out.parent.mkdir(parents=True, exist_ok=True)
    svg = build_svg(datetime.now(IST))
    out.write_text(svg, encoding="utf-8")
    print(f"Generated {out}")


if __name__ == "__main__":
    main()
