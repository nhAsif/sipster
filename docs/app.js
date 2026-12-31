(function () {
  'use strict';

  var prefersReducedMotion = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  var THEME_BG = {
    'teal-dark': '#071419',
    'teal-light': '#EFFBF9',
    'blue-dark': '#0B1024',
    'blue-light': '#F2F5FF',
    'sage-dark': '#0B160C',
    'sage-light': '#F1FCEE'
  };

  var SHAPES = {
    cookie7: 'M50.0,10.5 C52.9,12.6 54.5,17.2 57.3,17.8 C60.2,18.5 63.6,15.0 67.1,14.4 C70.7,13.8 76.4,12.2 78.7,14.0 C81.0,15.9 80.7,21.8 80.9,25.4 C81.1,29.0 78.5,33.0 79.7,35.7 C81.0,38.3 85.8,38.8 88.5,41.2 C91.2,43.6 96.0,47.1 96.0,50.0 C96.0,52.9 91.2,56.4 88.5,58.8 C85.8,61.2 81.0,61.7 79.7,64.3 C78.5,67.0 81.1,71.0 80.9,74.6 C80.7,78.2 81.0,84.1 78.7,86.0 C76.4,87.8 70.7,86.2 67.1,85.6 C63.6,85.0 60.2,81.5 57.3,82.2 C54.5,82.8 52.9,87.4 50.0,89.5 C47.1,91.6 42.6,95.5 39.8,94.8 C36.9,94.2 34.6,88.8 32.9,85.6 C31.1,82.4 31.7,77.6 29.4,75.8 C27.1,74.0 22.6,75.6 19.1,74.6 C15.6,73.7 9.8,72.6 8.6,70.0 C7.3,67.3 10.1,62.1 11.5,58.8 C12.9,55.5 17.0,52.9 17.0,50.0 C17.0,47.1 12.9,44.5 11.5,41.2 C10.1,37.9 7.3,32.7 8.6,30.0 C9.8,27.4 15.6,26.3 19.1,25.4 C22.6,24.4 27.1,26.0 29.4,24.2 C31.7,22.4 31.1,17.6 32.9,14.4 C34.6,11.2 36.9,5.8 39.8,5.2 C42.6,4.5 47.1,8.4 50.0,10.5 Z',
    arch: 'M12,86 L12,48 A38,38 0 0 1 88,48 L88,86 Q88,92 82,92 L18,92 Q12,92 12,86 Z',
    squircle: 'M50.0,7.0 C56.2,7.0 63.8,7.3 68.5,7.9 C73.1,8.5 75.2,9.5 77.9,10.7 C80.6,11.9 82.7,13.5 84.6,15.4 C86.5,17.3 88.1,19.4 89.3,22.1 C90.5,24.8 91.5,26.9 92.1,31.5 C92.7,36.2 93.0,43.8 93.0,50.0 C93.0,56.2 92.7,63.8 92.1,68.5 C91.5,73.1 90.5,75.2 89.3,77.9 C88.1,80.6 86.5,82.7 84.6,84.6 C82.7,86.5 80.6,88.1 77.9,89.3 C75.2,90.5 73.1,91.5 68.5,92.1 C63.8,92.7 56.2,93.0 50.0,93.0 C43.8,93.0 36.2,92.7 31.5,92.1 C26.9,91.5 24.8,90.5 22.1,89.3 C19.4,88.1 17.3,86.5 15.4,84.6 C13.5,82.7 11.9,80.6 10.7,77.9 C9.5,75.2 8.5,73.1 7.9,68.5 C7.3,63.8 7.0,56.2 7.0,50.0 C7.0,43.8 7.3,36.2 7.9,31.5 C8.5,26.9 9.5,24.8 10.7,22.1 C11.9,19.4 13.5,17.3 15.4,15.4 C17.3,13.5 19.4,11.9 22.1,10.7 C24.8,9.5 26.9,8.5 31.5,7.9 C36.2,7.3 43.8,7.0 50.0,7.0 Z',
    burst9: 'M50.0,11.5 C52.2,9.0 55.8,4.3 58.0,4.7 C60.2,5.1 61.9,10.7 63.2,13.8 C64.4,16.9 63.6,22.0 65.5,23.2 C67.4,24.3 71.5,21.0 74.7,20.5 C78.0,20.1 83.8,18.7 85.2,20.4 C86.7,22.1 84.4,27.6 83.3,30.7 C82.3,33.9 78.4,37.3 79.1,39.4 C79.9,41.5 85.1,41.5 87.9,43.3 C90.7,45.1 96.0,47.8 96.0,50.0 C96.0,52.2 90.7,54.9 87.9,56.7 C85.1,58.5 79.9,58.5 79.1,60.6 C78.4,62.7 82.3,66.1 83.3,69.2 C84.4,72.4 86.7,77.9 85.2,79.6 C83.8,81.3 78.0,79.9 74.7,79.5 C71.5,79.0 67.4,75.7 65.5,76.8 C63.6,78.0 64.4,83.1 63.2,86.2 C61.9,89.3 60.2,94.9 58.0,95.3 C55.8,95.7 52.2,91.0 50.0,88.5 C47.8,86.0 46.8,80.9 44.6,80.5 C42.4,80.1 39.8,84.6 36.8,86.2 C33.9,87.7 28.9,91.0 27.0,89.8 C25.1,88.7 25.4,82.8 25.3,79.5 C25.1,76.2 27.7,71.6 26.3,69.9 C24.8,68.2 19.9,69.9 16.7,69.2 C13.4,68.6 7.5,67.8 6.8,65.7 C6.0,63.6 10.0,59.3 12.1,56.7 C14.1,54.1 19.0,52.2 19.0,50.0 C19.0,47.8 14.1,45.9 12.1,43.3 C10.0,40.7 6.0,36.4 6.8,34.3 C7.5,32.2 13.4,31.4 16.7,30.8 C19.9,30.1 24.8,31.8 26.3,30.1 C27.7,28.4 25.1,23.8 25.3,20.5 C25.4,17.2 25.1,11.3 27.0,10.2 C28.9,9.0 33.9,12.3 36.8,13.8 C39.8,15.4 42.4,19.9 44.6,19.5 C46.8,19.1 47.8,14.0 50.0,11.5 Z'
  };

  var PLATFORMS = {
    linux: {
      badge: 'Automated Release',
      title: 'Linux Desktop (x64)',
      summary: 'Standalone uber-JAR built on ubuntu-latest with JDK 21 and bundled native Rust audio library.',
      artifact: 'sipster-<version>-desktop-linux-x64.jar',
      audio: 'cpal 0.18.2 (ALSA)',
      shell: 'Expanded rail + 7:5 DesktopCallingHubScreen',
      security: 'Secret Service (secret-tool), 0600 file fallback',
      data: '$XDG_DATA_HOME/sipster (or ~/.local/share/sipster)',
      deps: 'JDK 21, Rust stable, libasound2-dev, pkg-config, cmake',
      glyph: 'JAR',
      shape: SHAPES.cookie7,
      note: 'ProGuard trims release output and strips foreign-platform SQLite/JNA native binaries to keep downloads compact.'
    },
    android: {
      badge: 'Automated Release',
      title: 'Android (arm64-v8a)',
      summary: 'Signed release APK audited under 15 MB for API 26 to 36, with hardware echo cancellation and five M3 widgets.',
      artifact: 'sipster-<version>-android-arm64-v8a.apk',
      audio: '20 ms PCM AudioRecord/Track, BT SCO, USB',
      shell: 'Compact (< 600 dp) bottom bar + HorizontalPager',
      security: 'Android Keystore AES-256-GCM (usable while locked)',
      data: 'SQLDelight + SAF encrypted backups (PBKDF2 100k)',
      deps: 'JDK 21, Rust aarch64-linux-android, SDK 36, NDK 27 (or Termux)',
      glyph: 'APK',
      shape: SHAPES.arch,
      note: 'Includes self-managed Telecom, foreground SipCallService, sip:/sips:/tel: deep links, and boot-persistent alarms.'
    },
    windows: {
      badge: 'Automated Release',
      title: 'Windows Desktop (x64)',
      summary: 'Inno Setup EXE installer built on windows-latest and verified with a 5-second CI launch smoke test.',
      artifact: 'sipster-<version>-windows-x64-setup.exe',
      audio: 'cpal 0.18.2 (WASAPI)',
      shell: 'Expanded rail + 7:5 DesktopCallingHubScreen',
      security: 'Windows DPAPI-protected master key store',
      data: '%LOCALAPPDATA%/SIPster (or %APPDATA%/SIPster)',
      deps: 'JDK 21, Rust stable, Inno Setup 6',
      glyph: 'EXE',
      shape: SHAPES.squircle,
      note: 'Uses AWT system tray with live green/blue/gray status indicator and close-to-tray behavior.'
    },
    macos: {
      badge: 'Build From Source',
      title: 'macOS Desktop',
      summary: 'Compiles and runs from source via Gradle with native Keychain storage and CoreAudio device selection.',
      artifact: 'Gradle packageReleaseUberJarForCurrentOS (source build)',
      audio: 'cpal 0.18.2 (CoreAudio)',
      shell: 'Expanded rail + 7:5 DesktopCallingHubScreen',
      security: 'macOS Keychain via /usr/bin/security',
      data: '~/Library/Application Support/SIPster',
      deps: 'JDK 21, Rust stable, Xcode command line tools',
      glyph: 'SRC',
      shape: SHAPES.burst9,
      note: 'Gradle includes macOS bundle metadata; GitHub Actions releases currently publish Android, Linux, and Windows.'
    }
  };

  var SCREENS = {
    calling: [
      {
        src: 'screenshots/incallui.png',
        title: 'Active Call UI',
        group: 'Calling',
        desc: 'Full-screen call controls for mute, speaker, hold, in-call DTMF dialpad, blind transfer, WAV recording, and audio route selection with transport and codec metadata.'
      },
      {
        src: 'screenshots/01_recents.png',
        title: 'Recents',
        group: 'Calling',
        desc: 'Groups consecutive calls (up to 99 per entry) with direction labels, relative timestamps, durations, recording indicators, and a top-bar balance chip.'
      },
      {
        src: 'screenshots/02_contacts.png',
        title: 'Contacts',
        group: 'Calling',
        desc: 'Combines local SQLDelight storage, Android ContactsContract sync, and Google Contacts CSV import with T9 search matching.'
      },
      {
        src: 'screenshots/04_keypad.png',
        title: 'Keypad',
        group: 'Calling',
        desc: 'T9 dialpad supporting SIP URIs, live contact suggestions, and per-minute BDT tariff estimates before dialing.'
      }
    ],
    balances: [
      {
        src: 'screenshots/05_balances.png',
        title: 'Balances and Carrier Portals',
        group: 'Balances and Audio',
        desc: 'Unified SIP and mobile SIM balance view with drag-and-drop card ordering, configurable header chips, expiry dates, and carrier portal dialogs.'
      },
      {
        src: 'screenshots/03_stats.png',
        title: 'Stats',
        group: 'Balances and Audio',
        desc: 'Outgoing call totals, per-number duration and cost breakdowns, AmarIP account CDRs, SIM/USSD balances, and recordings summary.'
      },
      {
        src: 'screenshots/06_call_scheduler.png',
        title: 'Call Scheduler',
        group: 'Balances and Audio',
        desc: 'One-off outbound SIP call reminders with line selection, notes, live countdowns, exact or inexact AlarmManager alerts, snooze, and reboot persistence.'
      },
      {
        src: 'screenshots/07_audio_codecs.png',
        title: 'Audio Codecs',
        group: 'Balances and Audio',
        desc: 'Quick presets (Auto, HD Voice, Standard, Low Data), sample rate and bandwidth details, and fallback checks across six codec entries.'
      },
      {
        src: 'screenshots/08_recordings.png',
        title: 'Recordings',
        group: 'Balances and Audio',
        desc: 'Lists recorded WAV calls with duration and file size, in-app playback toggle, Android FileProvider sharing, and delete confirmation.'
      }
    ],
    diagnostics: [
      {
        src: 'screenshots/09_activity_log.png',
        title: 'SIP Activity Log',
        group: 'Diagnostics and Settings',
        desc: 'Searchable viewer for SIP signaling events and app logs with category filter chips.'
      },
      {
        src: 'screenshots/10_server_inspector.png',
        title: 'Server Inspector',
        group: 'Diagnostics and Settings',
        desc: 'Checks DNS resolution and latency, SIP registration and transport state, active call audio quality, and AmarIP/Webvoice CDR reachability.'
      },
      {
        src: 'screenshots/11_settings_accounts.png',
        title: 'Settings: Accounts and Audio',
        group: 'Diagnostics and Settings',
        desc: 'Multi-account SIP credentials, transport, calling behavior, and audio preferences arranged in grouped Material 3 Expressive cards.'
      },
      {
        src: 'screenshots/12_settings_tools.png',
        title: 'Settings: Tools and System',
        group: 'Diagnostics and Settings',
        desc: 'Access to notifications, diagnostics, call scheduler, activity log, server inspector, and encrypted backup and restore.'
      }
    ]
  };

  var ALL_LIGHTBOX_ITEMS = SCREENS.calling
    .concat(SCREENS.balances)
    .concat(SCREENS.diagnostics)
    .concat([
      {
        src: 'screenshots/widgets.png',
        title: 'Android Home Screen Widgets',
        group: 'Widgets',
        desc: 'Balances and compact balance home screen widgets styled with Material 3 dynamic colors and tonal surfaces.'
      }
    ]);

  // Theme and MD3 dynamic color seed controls
  var themeToggle = document.getElementById('theme-toggle');
  var themeLabel = themeToggle.querySelector('.theme-label');
  var themeColorMeta = document.querySelector('meta[name="theme-color"]');
  var seedButtons = document.querySelectorAll('[data-seed-btn]');

  function syncMetaColor() {
    var theme = document.documentElement.getAttribute('data-theme') || 'dark';
    var seed = document.documentElement.getAttribute('data-seed') || 'teal';
    if (themeColorMeta) {
      themeColorMeta.setAttribute('content', THEME_BG[seed + '-' + theme] || '#071419');
    }
  }

  function applyTheme(theme) {
    var next = theme === 'light' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', next);
    themeToggle.setAttribute('aria-pressed', String(next === 'light'));
    themeToggle.setAttribute(
      'aria-label',
      next === 'light' ? 'Switch to dark theme' : 'Switch to light theme'
    );
    themeLabel.textContent = next === 'light' ? 'Dark' : 'Light';
    syncMetaColor();
    try {
      localStorage.setItem('sipster-theme', next);
    } catch (e) {}
  }

  function applySeed(seed) {
    var next = seed === 'blue' || seed === 'sage' ? seed : 'teal';
    document.documentElement.setAttribute('data-seed', next);
    seedButtons.forEach(function (btn) {
      btn.setAttribute('aria-pressed', String(btn.dataset.seedBtn === next));
    });
    syncMetaColor();
    try {
      localStorage.setItem('sipster-seed-v2', next);
    } catch (e) {}
  }

  applyTheme(document.documentElement.getAttribute('data-theme') || 'dark');
  applySeed(document.documentElement.getAttribute('data-seed') || 'teal');

  themeToggle.addEventListener('click', function () {
    var current = document.documentElement.getAttribute('data-theme');
    applyTheme(current === 'light' ? 'dark' : 'light');
  });

  seedButtons.forEach(function (btn) {
    btn.addEventListener('click', function () {
      applySeed(btn.dataset.seedBtn);
    });
  });

  // Progressive scroll reveal choreography (supports directional + stagger grids)
  var revealItems = document.querySelectorAll('.reveal, .reveal-left, .reveal-right, .reveal-scale, .stagger-grid');
  if ('IntersectionObserver' in window && !prefersReducedMotion) {
    document.documentElement.classList.add('js-ready');
    var revealObserver = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) {
            entry.target.classList.add('is-visible');
            revealObserver.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.08, rootMargin: '0px 0px -30px 0px' }
    );
    revealItems.forEach(function (el) {
      revealObserver.observe(el);
    });
  } else {
    revealItems.forEach(function (el) {
      el.classList.add('is-visible');
    });
  }

  // Verified Rust constant count-up animation (triggers once when scrolled into view)
  var countNodes = document.querySelectorAll('[data-count-to]');
  function animateCount(el) {
    var target = parseFloat(el.getAttribute('data-count-to'));
    var suffix = el.getAttribute('data-suffix') || '';
    if (!isFinite(target) || prefersReducedMotion) {
      el.textContent = (isFinite(target) ? String(target) : el.textContent) + (isFinite(target) ? suffix : '');
      return;
    }
    var duration = target > 500 ? 850 : 620;
    var start = null;
    function step(ts) {
      if (start === null) start = ts;
      var progress = Math.min(1, (ts - start) / duration);
      var eased = 1 - Math.pow(1 - progress, 3);
      var value = Math.round(eased * target);
      el.textContent = value + suffix;
      if (progress < 1) {
        window.requestAnimationFrame(step);
      } else {
        el.textContent = target + suffix;
      }
    }
    window.requestAnimationFrame(step);
  }

  if (countNodes.length > 0 && 'IntersectionObserver' in window && !prefersReducedMotion) {
    var countObserver = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) {
            animateCount(entry.target);
            countObserver.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.25 }
    );
    countNodes.forEach(function (node) {
      countObserver.observe(node);
    });
  }

  // Scroll-linked progress bar and Material shape parallax rotation
  var progressBar = document.getElementById('scroll-progress-bar');
  var heroShapeMain = document.getElementById('hero-shape-main');
  var heroShapeAccent = document.getElementById('hero-shape-accent');
  var widgetsShapeAccent = document.getElementById('widgets-shape-accent');
  var ticking = false;

  function updateScrollEffects() {
    var scrollTop = window.pageYOffset || document.documentElement.scrollTop || 0;
    var maxScroll = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
    var ratio = Math.min(1, Math.max(0, scrollTop / maxScroll));

    if (progressBar) {
      progressBar.style.transform = 'scaleX(' + ratio.toFixed(4) + ')';
    }

    if (!prefersReducedMotion) {
      var angle = Math.min(scrollTop * 0.08, 95);
      if (heroShapeMain) {
        heroShapeMain.style.transform = 'rotate(' + angle.toFixed(1) + 'deg) translateY(' + Math.min(scrollTop * 0.04, 28).toFixed(1) + 'px)';
      }
      if (heroShapeAccent) {
        heroShapeAccent.style.transform = 'rotate(' + (-angle * 1.15).toFixed(1) + 'deg) translateY(' + (-Math.min(scrollTop * 0.03, 20)).toFixed(1) + 'px)';
      }
      if (widgetsShapeAccent) {
        var wRect = widgetsShapeAccent.getBoundingClientRect();
        var viewH = window.innerHeight || 800;
        if (wRect.bottom > -100 && wRect.top < viewH + 100) {
          var wProg = Math.min(1, Math.max(0, (viewH - wRect.top) / (viewH + wRect.height)));
          var wAngle = (wProg - 0.5) * 44;
          widgetsShapeAccent.style.transform = 'rotate(' + wAngle.toFixed(1) + 'deg) scale(' + (0.96 + wProg * 0.07).toFixed(3) + ')';
        }
      }
    }
    ticking = false;
  }

  window.addEventListener(
    'scroll',
    function () {
      if (!ticking) {
        ticking = true;
        window.requestAnimationFrame(updateScrollEffects);
      }
    },
    { passive: true }
  );
  updateScrollEffects();

  // Sliding active pill indicator for connected tab/filter groups (supports multi-row wrapping)
  var sliderGroups = Array.prototype.slice.call(document.querySelectorAll('.connected-group.has-slider'));
  function syncSlider(group) {
    var slider = group.querySelector('.tab-slider');
    if (!slider) return;
    var active = group.querySelector('[aria-selected="true"], .is-active');
    if (!active || active.offsetWidth === 0 || active.offsetHeight === 0) {
      slider.style.width = '0px';
      slider.style.height = '0px';
      group.classList.remove('slider-ready');
      return;
    }
    slider.style.width = active.offsetWidth + 'px';
    slider.style.height = active.offsetHeight + 'px';
    slider.style.transform = 'translate3d(' + active.offsetLeft + 'px, ' + active.offsetTop + 'px, 0)';
    group.classList.add('slider-ready');
  }
  function syncAllSliders() {
    sliderGroups.forEach(syncSlider);
  }
  window.addEventListener('resize', syncAllSliders, { passive: true });
  if ('ResizeObserver' in window) {
    var sliderResizeObserver = new ResizeObserver(function () {
      syncAllSliders();
    });
    sliderGroups.forEach(function (group) {
      sliderResizeObserver.observe(group);
    });
  }
  if (document.fonts && document.fonts.ready) {
    document.fonts.ready.then(syncAllSliders);
  }
  setTimeout(syncAllSliders, 60);

  // Interactive Desktop Calling Hub dialpad preview (prefix categories from CallRates.kt)
  var demoInput = document.getElementById('demo-dial-input');
  var demoRate = document.getElementById('demo-rate-output');
  var demoBack = document.getElementById('demo-backspace');
  var demoClear = document.getElementById('demo-clear');

  function describeDemoPrefix(raw) {
    var val = String(raw || '').trim();
    if (!val) return 'Enter digits, USSD code, or SIP URI to preview.';
    if (val.indexOf('@') >= 0 || val.toLowerCase().indexOf('sip:') === 0) {
      return 'SIP URI dialing mode detected.';
    }
    if (val.charAt(0) === '*' || val.charAt(val.length - 1) === '#') {
      return 'USSD code pattern (carrier balance query on Android).';
    }
    var digits = val.replace(/[^0-9]/g, '');
    if (digits.indexOf('096') === 0) return 'Prefix 096: Bangladesh IP telephony range.';
    if (digits.indexOf('01') === 0) return 'Prefix 01: Bangladesh mobile range.';
    if (digits.indexOf('100') === 0) return 'Prefix 100: Bangladesh short service code.';
    if (digits.indexOf('123') === 0) return 'Prefix 123: Bangladesh short service code.';
    if (digits.indexOf('131') === 0) return 'Prefix 131: Bangladesh short service code.';
    if (digits.indexOf('16') === 0) return 'Prefix 16: Bangladesh short service code.';
    return 'Preview input ready (' + digits.length + ' digits).';
  }

  function updateDemoRate() {
    if (demoInput && demoRate) {
      demoRate.textContent = describeDemoPrefix(demoInput.value);
      if (!prefersReducedMotion) {
        demoRate.classList.remove('hub-rate-bump');
        void demoRate.offsetWidth;
        demoRate.classList.add('hub-rate-bump');
      }
    }
  }

  if (demoInput) {
    demoInput.addEventListener('input', updateDemoRate);
    document.querySelectorAll('[data-demo-key]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        if (demoInput.value.length < 32) {
          demoInput.value += btn.dataset.demoKey;
          updateDemoRate();
        }
        if (!prefersReducedMotion) {
          btn.classList.remove('hub-key-pulse');
          void btn.offsetWidth;
          btn.classList.add('hub-key-pulse');
        }
      });
    });
    document.querySelectorAll('[data-demo-dial]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        demoInput.value = btn.dataset.demoDial;
        updateDemoRate();
      });
    });
    if (demoBack) {
      demoBack.addEventListener('click', function () {
        demoInput.value = demoInput.value.slice(0, -1);
        updateDemoRate();
      });
    }
    if (demoClear) {
      demoClear.addEventListener('click', function () {
        demoInput.value = '';
        updateDemoRate();
      });
    }
    updateDemoRate();
  }

  // Mobile navigation drawer with focus return and Escape dismissal
  var menuToggle = document.getElementById('menu-toggle');
  var drawer = document.getElementById('mobile-drawer');
  var drawerClose = document.getElementById('drawer-close');
  var drawerBackdrop = drawer.querySelector('[data-close-drawer]');
  var drawerLinks = drawer.querySelectorAll('.mobile-nav-links a');

  function openDrawer() {
    drawer.hidden = false;
    menuToggle.setAttribute('aria-expanded', 'true');
    drawerClose.focus();
  }

  function closeDrawer(restoreFocus) {
    drawer.hidden = true;
    menuToggle.setAttribute('aria-expanded', 'false');
    if (restoreFocus) menuToggle.focus();
  }

  menuToggle.addEventListener('click', function () {
    if (drawer.hidden) {
      openDrawer();
    } else {
      closeDrawer(true);
    }
  });

  drawerClose.addEventListener('click', function () {
    closeDrawer(true);
  });

  drawerBackdrop.addEventListener('click', function () {
    closeDrawer(true);
  });

  drawerLinks.forEach(function (link) {
    link.addEventListener('click', function () {
      closeDrawer(false);
    });
  });

  document.addEventListener('keydown', function (event) {
    if (event.key === 'Escape' && !drawer.hidden) {
      closeDrawer(true);
    }
  });

  function bindArrowTabs(tabs, onSelect) {
    tabs.forEach(function (tab, index) {
      tab.addEventListener('keydown', function (event) {
        var nextIndex = null;
        if (event.key === 'ArrowRight') nextIndex = (index + 1) % tabs.length;
        if (event.key === 'ArrowLeft') nextIndex = (index - 1 + tabs.length) % tabs.length;
        if (event.key === 'Home') nextIndex = 0;
        if (event.key === 'End') nextIndex = tabs.length - 1;
        if (nextIndex !== null) {
          event.preventDefault();
          tabs[nextIndex].focus();
          onSelect(tabs[nextIndex]);
        }
      });
    });
  }

  // Interactive Cross-Platform Inspector (#platforms)
  var platformTabs = Array.prototype.slice.call(document.querySelectorAll('[data-platform]'));
  var platformPanel = document.getElementById('platform-detail-panel');
  var piBadge = document.getElementById('pi-badge');
  var piTitle = document.getElementById('pi-title');
  var piSummary = document.getElementById('pi-summary');
  var piArtifact = document.getElementById('pi-artifact');
  var piAudio = document.getElementById('pi-audio');
  var piShell = document.getElementById('pi-shell');
  var piSecurity = document.getElementById('pi-security');
  var piData = document.getElementById('pi-data');
  var piDeps = document.getElementById('pi-deps');
  var piGlyph = document.getElementById('pi-glyph');
  var piNote = document.getElementById('pi-note');
  var piShapePath = document.getElementById('pi-shape-path');
  var piShapeSvg = document.getElementById('pi-shape-svg');

  function selectPlatform(key) {
    var data = PLATFORMS[key] || PLATFORMS.linux;
    platformTabs.forEach(function (tab) {
      var selected = tab.dataset.platform === key;
      tab.setAttribute('aria-selected', String(selected));
      tab.tabIndex = selected ? 0 : -1;
      if (selected && platformPanel) {
        platformPanel.setAttribute('aria-labelledby', tab.id);
      }
    });

    if (piBadge) piBadge.textContent = data.badge;
    if (piTitle) piTitle.textContent = data.title;
    if (piSummary) piSummary.textContent = data.summary;
    if (piArtifact) piArtifact.textContent = data.artifact;
    if (piAudio) piAudio.textContent = data.audio;
    if (piShell) piShell.textContent = data.shell;
    if (piSecurity) piSecurity.textContent = data.security;
    if (piData) piData.textContent = data.data;
    if (piDeps) piDeps.textContent = data.deps;
    if (piGlyph) piGlyph.textContent = data.glyph;
    if (piNote) piNote.textContent = data.note;
    if (piShapePath) piShapePath.setAttribute('d', data.shape);

    if (!prefersReducedMotion && piShapeSvg) {
      piShapeSvg.classList.remove('inspector-shape-swap');
      void piShapeSvg.offsetWidth;
      piShapeSvg.classList.add('inspector-shape-swap');
    }
    syncAllSliders();
  }

  platformTabs.forEach(function (tab) {
    tab.addEventListener('click', function () {
      selectPlatform(tab.dataset.platform);
    });
  });

  bindArrowTabs(platformTabs, function (tab) {
    selectPlatform(tab.dataset.platform);
  });

  // Interactive screenshot gallery
  var categoryTabs = Array.prototype.slice.call(document.querySelectorAll('[data-category]'));
  var galleryPanel = document.getElementById('gallery-panel');
  var stageImage = document.getElementById('stage-image');
  var stageTitle = document.getElementById('stage-title');
  var stageGroup = document.getElementById('stage-group');
  var stageDesc = document.getElementById('stage-desc');
  var thumbList = document.getElementById('thumb-list');
  var activeCategory = 'calling';
  var activeSrc = SCREENS.calling[0].src;

  function renderStage(item, animate) {
    activeSrc = item.src;
    stageImage.src = item.src;
    stageImage.alt = item.title + ': ' + item.desc;
    stageTitle.textContent = item.title;
    stageGroup.textContent = item.group;
    stageDesc.textContent = item.desc;

    if (animate && !prefersReducedMotion) {
      stageImage.classList.remove('stage-swap-anim');
      void stageImage.offsetWidth;
      stageImage.classList.add('stage-swap-anim');
    }

    var buttons = thumbList.querySelectorAll('.thumb-btn');
    buttons.forEach(function (btn) {
      btn.setAttribute('aria-current', btn.dataset.src === item.src ? 'true' : 'false');
    });
  }

  function renderCategory(category, animate) {
    activeCategory = category;
    var items = SCREENS[category] || SCREENS.calling;

    categoryTabs.forEach(function (tab) {
      var selected = tab.dataset.category === category;
      tab.setAttribute('aria-selected', String(selected));
      tab.tabIndex = selected ? 0 : -1;
      if (selected) {
        galleryPanel.setAttribute('aria-labelledby', tab.id);
      }
    });

    thumbList.innerHTML = '';
    items.forEach(function (item) {
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'thumb-btn';
      btn.dataset.src = item.src;
      btn.setAttribute('role', 'listitem');
      btn.setAttribute('aria-current', item.src === items[0].src ? 'true' : 'false');

      var img = document.createElement('img');
      img.src = item.src;
      img.alt = '';
      img.width = 1080;
      img.height = 2400;
      img.loading = 'lazy';
      img.decoding = 'async';

      var label = document.createElement('span');
      label.textContent = item.title;

      btn.appendChild(img);
      btn.appendChild(label);
      btn.addEventListener('click', function () {
        renderStage(item, true);
      });
      thumbList.appendChild(btn);
    });

    renderStage(items[0], animate);
    syncAllSliders();
  }

  categoryTabs.forEach(function (tab) {
    tab.addEventListener('click', function () {
      renderCategory(tab.dataset.category, true);
    });
  });

  bindArrowTabs(categoryTabs, function (tab) {
    renderCategory(tab.dataset.category, true);
  });

  renderCategory(activeCategory, false);

  // Full-resolution lightbox dialog
  var lightbox = document.getElementById('lightbox');
  var lightboxImg = document.getElementById('lightbox-img');
  var lightboxTitle = document.getElementById('lightbox-title');
  var lightboxCaption = document.getElementById('lightbox-caption');
  var lightboxPrev = document.getElementById('lightbox-prev');
  var lightboxNext = document.getElementById('lightbox-next');
  var lightboxClose = document.getElementById('lightbox-close');
  var lightboxIndex = 0;
  var lastLightboxTrigger = null;

  function showLightboxItem(index) {
    var total = ALL_LIGHTBOX_ITEMS.length;
    lightboxIndex = (index + total) % total;
    var item = ALL_LIGHTBOX_ITEMS[lightboxIndex];
    lightboxImg.src = item.src;
    lightboxImg.alt = item.title + ': ' + item.desc;
    lightboxTitle.textContent = item.title;
    lightboxCaption.textContent = item.group + ' (' + (lightboxIndex + 1) + ' of ' + total + ')';
  }

  function openLightboxBySrc(src, triggerEl) {
    var found = ALL_LIGHTBOX_ITEMS.findIndex(function (item) {
      return item.src === src;
    });
    lastLightboxTrigger = triggerEl || null;
    showLightboxItem(found >= 0 ? found : 0);
    if (typeof lightbox.showModal === 'function') {
      lightbox.showModal();
    } else {
      lightbox.setAttribute('open', '');
    }
    lightboxClose.focus();
  }

  function closeLightbox() {
    if (typeof lightbox.close === 'function') {
      lightbox.close();
    } else {
      lightbox.removeAttribute('open');
    }
  }

  lightbox.addEventListener('close', function () {
    if (lastLightboxTrigger) {
      lastLightboxTrigger.focus();
      lastLightboxTrigger = null;
    }
  });

  lightbox.addEventListener('click', function (event) {
    if (event.target === lightbox) closeLightbox();
  });

  document.getElementById('open-lightbox').addEventListener('click', function () {
    openLightboxBySrc(activeSrc, this);
  });

  document.getElementById('zoom-btn').addEventListener('click', function () {
    openLightboxBySrc(activeSrc, this);
  });

  document.getElementById('open-widgets-lightbox').addEventListener('click', function () {
    openLightboxBySrc('screenshots/widgets.png', this);
  });

  // Hero 3-phone screenshot fan -> open exact screen in full-resolution lightbox
  document.querySelectorAll('[data-open-lightbox-src]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      openLightboxBySrc(btn.dataset.openLightboxSrc, btn);
    });
  });

  // Populate swipeable top screenshot reel with all 13 app captures
  var screensReel = document.getElementById('screens-reel');
  if (screensReel) {
    var reelItems = SCREENS.calling.concat(SCREENS.balances).concat(SCREENS.diagnostics);
    reelItems.forEach(function (item) {
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'reel-card';
      btn.setAttribute('role', 'listitem');
      btn.setAttribute('aria-label', 'Inspect ' + item.title + ' screenshot in full resolution');

      var media = document.createElement('span');
      media.className = 'reel-card-media';
      var img = document.createElement('img');
      img.src = item.src;
      img.alt = item.title;
      img.width = 1080;
      img.height = 2400;
      img.loading = 'lazy';
      img.decoding = 'async';
      media.appendChild(img);

      var meta = document.createElement('span');
      meta.className = 'reel-card-meta';
      var title = document.createElement('strong');
      title.textContent = item.title;
      var group = document.createElement('span');
      group.textContent = item.group;
      meta.appendChild(title);
      meta.appendChild(group);

      btn.appendChild(media);
      btn.appendChild(meta);
      btn.addEventListener('click', function () {
        openLightboxBySrc(item.src, btn);
      });
      screensReel.appendChild(btn);
    });
  }

  lightboxPrev.addEventListener('click', function () {
    showLightboxItem(lightboxIndex - 1);
  });

  lightboxNext.addEventListener('click', function () {
    showLightboxItem(lightboxIndex + 1);
  });

  lightboxClose.addEventListener('click', closeLightbox);

  lightbox.addEventListener('keydown', function (event) {
    if (event.key === 'ArrowLeft') showLightboxItem(lightboxIndex - 1);
    if (event.key === 'ArrowRight') showLightboxItem(lightboxIndex + 1);
  });

  // Audio codec support filter
  var codecFilterBtns = document.querySelectorAll('[data-codec-filter]');
  var codecRows = document.querySelectorAll('#codec-tbody tr');
  var codecStatus = document.getElementById('codec-status');

  codecFilterBtns.forEach(function (btn) {
    btn.addEventListener('click', function () {
      var mode = btn.dataset.codecFilter;
      var visibleCount = 0;

      codecFilterBtns.forEach(function (other) {
        var active = other === btn;
        other.classList.toggle('is-active', active);
        other.setAttribute('aria-pressed', String(active));
      });

      codecRows.forEach(function (row) {
        var show = mode === 'all' || row.dataset.support === mode;
        row.hidden = !show;
        if (show) visibleCount += 1;
      });

      codecStatus.textContent = 'Showing ' + visibleCount + (visibleCount === 1 ? ' codec.' : ' codecs.');
      syncAllSliders();
    });
  });

  // Install tab switcher
  var installTabs = Array.prototype.slice.call(document.querySelectorAll('[data-install-tab]'));
  var panelReleases = document.getElementById('panel-releases');
  var panelSource = document.getElementById('panel-source');

  function selectInstallTab(tab) {
    var target = tab.dataset.installTab;
    installTabs.forEach(function (other) {
      var active = other === tab;
      other.setAttribute('aria-selected', String(active));
      other.tabIndex = active ? 0 : -1;
    });
    panelReleases.hidden = target !== 'releases';
    panelSource.hidden = target !== 'source';
    syncAllSliders();
  }

  installTabs.forEach(function (tab) {
    tab.addEventListener('click', function () {
      selectInstallTab(tab);
    });
  });

  bindArrowTabs(installTabs, selectInstallTab);

  // Copy command buttons
  document.querySelectorAll('.copy-btn').forEach(function (btn) {
    btn.addEventListener('click', function () {
      var targetEl = document.getElementById(btn.dataset.copyTarget);
      if (!targetEl) return;
      var text = targetEl.textContent;

      function markCopied() {
        btn.textContent = 'Copied';
        setTimeout(function () {
          btn.textContent = 'Copy';
        }, 2000);
      }

      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(markCopied).catch(function () {
          fallbackCopy(text, markCopied);
        });
      } else {
        fallbackCopy(text, markCopied);
      }
    });
  });

  function fallbackCopy(text, onDone) {
    var area = document.createElement('textarea');
    area.value = text;
    area.setAttribute('readonly', '');
    area.style.position = 'fixed';
    area.style.opacity = '0';
    document.body.appendChild(area);
    area.select();
    try {
      if (document.execCommand('copy')) onDone();
    } catch (e) {}
    document.body.removeChild(area);
  }

  // Live GitHub Releases data view with cache, live API, and same-origin snapshot fallback
  var CACHE_KEY = 'sipster-releases-cache-v2';
  var CACHE_TTL_MS = 5 * 60 * 1000;
  var FALLBACK_RELEASES = [
    {
      tag_name: 'v3.0.0',
      name: 'SIPster v3.0.0',
      published_at: '2026-12-31T08:33:24Z',
      html_url: 'https://github.com/nhAsif/sipster/releases/tag/v3.0.0',
      draft: false,
      prerelease: false,
      assets: [
        {
          name: 'sipster-3.0.0-android-arm64-v8a.apk',
          size: 4617628,
          browser_download_url: 'https://github.com/nhAsif/sipster/releases/download/v3.0.0/sipster-3.0.0-android-arm64-v8a.apk'
        },
        {
          name: 'sipster-3.0.0-desktop-linux-x64.jar',
          size: 28414903,
          browser_download_url: 'https://github.com/nhAsif/sipster/releases/download/v3.0.0/sipster-3.0.0-desktop-linux-x64.jar'
        },
        {
          name: 'sipster-3.0.0-windows-x64-setup.exe',
          size: 52278272,
          browser_download_url: 'https://github.com/nhAsif/sipster/releases/download/v3.0.0/sipster-3.0.0-windows-x64-setup.exe'
        },
        {
          name: 'SHA256SUMS.txt',
          size: 312,
          browser_download_url: 'https://github.com/nhAsif/sipster/releases/download/v3.0.0/SHA256SUMS.txt'
        }
      ]
    }
  ];

  var heroReleaseValue = document.getElementById('hero-release-value');
  var stateLoading = document.getElementById('release-state-loading');
  var stateError = document.getElementById('release-state-error');
  var stateEmpty = document.getElementById('release-state-empty');
  var errorMsg = document.getElementById('release-error-msg');
  var releaseContent = document.getElementById('release-content');
  var releaseNotice = document.getElementById('release-notice');
  var releaseNoticeText = document.getElementById('release-notice-text');
  var retryLiveBtn = document.getElementById('retry-live-btn');
  var releaseTitle = document.getElementById('release-title');
  var releaseMeta = document.getElementById('release-meta');
  var releasePageLink = document.getElementById('release-page-link');
  var releaseAssets = document.getElementById('release-assets');
  var recentWrap = document.getElementById('recent-releases-wrap');
  var historyToggle = document.getElementById('history-toggle');
  var historyLabel = document.getElementById('history-toggle-label');
  var historyPanel = document.getElementById('history-panel');
  var historyList = document.getElementById('history-list');

  function formatBytes(bytes) {
    if (typeof bytes !== 'number' || !isFinite(bytes)) return '';
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
    return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
  }

  function formatDownloads(count) {
    if (typeof count !== 'number' || !isFinite(count) || count < 0) return '';
    var rounded = Math.floor(count);
    return rounded.toLocaleString('en-US') + (rounded === 1 ? ' download' : ' downloads');
  }

  function isBinaryAsset(name) {
    var lower = String(name || '').toLowerCase();
    return lower.endsWith('.apk') || lower.endsWith('.jar') || lower.endsWith('.exe');
  }

  function countReleaseDownloads(release) {
    var assets = release && Array.isArray(release.assets) ? release.assets : [];
    var binaries = assets.filter(function (a) { return a && isBinaryAsset(a.name); });
    var target = binaries.length > 0 ? binaries : assets;
    var hasCount = false;
    var total = 0;
    target.forEach(function (a) {
      if (a && typeof a.download_count === 'number' && isFinite(a.download_count) && a.download_count >= 0) {
        hasCount = true;
        total += Math.floor(a.download_count);
      }
    });
    return hasCount ? total : null;
  }

  function formatDate(iso) {
    if (!iso) return '';
    var date = new Date(iso);
    if (isNaN(date.getTime())) return '';
    return date.toLocaleDateString('en-US', {
      year: 'numeric',
      month: 'short',
      day: 'numeric'
    });
  }

  function describeAsset(name) {
    var lower = String(name || '').toLowerCase();
    if (lower.endsWith('.apk')) return { label: 'Android APK (arm64-v8a)', tag: 'APK', cls: 'asset-shape-apk' };
    if (lower.endsWith('.jar')) return { label: 'Linux Desktop uber-JAR (x64)', tag: 'JAR', cls: 'asset-shape-jar' };
    if (lower.endsWith('.exe')) return { label: 'Windows Setup Installer (x64)', tag: 'EXE', cls: '' };
    if (lower.indexOf('sha256') >= 0) return { label: 'SHA-256 Checksums', tag: 'SHA', cls: 'asset-shape-sum' };
    return { label: 'Release Asset', tag: 'BIN', cls: 'asset-shape-sum' };
  }

  function setReleaseView(state) {
    stateLoading.hidden = state !== 'loading';
    stateError.hidden = state !== 'error';
    stateEmpty.hidden = state !== 'empty';
    releaseContent.hidden = state !== 'ready';
  }

  function readCachedReleases() {
    try {
      var raw = localStorage.getItem(CACHE_KEY);
      if (!raw) return null;
      var parsed = JSON.parse(raw);
      if (!parsed || !Array.isArray(parsed.data) || !parsed.ts) return null;
      if (Date.now() - parsed.ts > CACHE_TTL_MS) return null;
      return parsed.data;
    } catch (e) {
      return null;
    }
  }

  function writeCachedReleases(data) {
    try {
      localStorage.setItem(CACHE_KEY, JSON.stringify({ ts: Date.now(), data: data }));
    } catch (e) {}
  }

  function renderReleases(releases, noticeMessage) {
    var published = Array.isArray(releases)
      ? releases.filter(function (r) { return r && !r.draft; })
      : [];

    if (published.length === 0) {
      heroReleaseValue.textContent = 'No published release yet';
      setReleaseView('empty');
      return;
    }

    var latest = published.find(function (r) { return !r.prerelease; }) || published[0];
    var dateLabel = formatDate(latest.published_at);
    heroReleaseValue.textContent = latest.tag_name + (dateLabel ? ' (' + dateLabel + ')' : '');

    if (noticeMessage && releaseNotice && releaseNoticeText) {
      releaseNoticeText.textContent = noticeMessage;
      releaseNotice.hidden = false;
    } else if (releaseNotice) {
      releaseNotice.hidden = true;
    }

    releaseTitle.textContent = latest.name || latest.tag_name;
    var latestDownloads = countReleaseDownloads(latest);
    var latestDownloadsLabel = latestDownloads !== null ? formatDownloads(latestDownloads) : '';
    var metaParts = ['Tag ' + latest.tag_name + (dateLabel ? ', published ' + dateLabel : '')];
    if (latestDownloadsLabel) metaParts.push(latestDownloadsLabel);
    releaseMeta.textContent = metaParts.join(' · ');
    releasePageLink.href = latest.html_url || 'https://github.com/nhAsif/sipster/releases';

    releaseAssets.innerHTML = '';
    var assets = Array.isArray(latest.assets) ? latest.assets : [];

    if (assets.length === 0) {
      var noAsset = document.createElement('div');
      noAsset.className = 'group-item asset-row';
      noAsset.setAttribute('role', 'listitem');
      noAsset.textContent = 'No downloadable assets are attached to this release.';
      releaseAssets.appendChild(noAsset);
    } else {
      assets.forEach(function (asset) {
        var meta = describeAsset(asset.name);
        var row = document.createElement('div');
        row.className = 'group-item asset-row';
        row.setAttribute('role', 'listitem');

        var lead = document.createElement('div');
        lead.className = 'asset-lead';

        var badge = document.createElement('span');
        badge.className = 'asset-shape-badge ' + meta.cls;
        badge.setAttribute('aria-hidden', 'true');
        badge.textContent = meta.tag;

        var info = document.createElement('div');
        info.className = 'asset-info';

        var title = document.createElement('div');
        title.className = 'asset-title';
        title.textContent = meta.label;

        var file = document.createElement('div');
        file.className = 'asset-file';
        file.textContent = asset.name;

        var size = document.createElement('div');
        size.className = 'asset-size';
        var assetParts = [];
        var bytesLabel = formatBytes(asset.size);
        var countLabel = formatDownloads(asset.download_count);
        if (bytesLabel) assetParts.push(bytesLabel);
        if (countLabel) assetParts.push(countLabel);
        size.textContent = assetParts.join(' · ');

        info.appendChild(title);
        info.appendChild(file);
        info.appendChild(size);

        lead.appendChild(badge);
        lead.appendChild(info);

        var link = document.createElement('a');
        var isPrimary = meta.tag === 'APK' || meta.tag === 'JAR';
        link.className = isPrimary ? 'btn btn-primary btn-morph' : 'btn btn-tonal btn-morph';
        link.href = asset.browser_download_url;
        link.rel = 'noopener noreferrer';
        link.textContent = meta.tag === 'SHA' ? 'View checksums' : 'Download';

        row.appendChild(lead);
        row.appendChild(link);
        releaseAssets.appendChild(row);
      });
    }

    if (published.length > 1) {
      historyList.innerHTML = '';
      published.forEach(function (rel) {
        var item = document.createElement('div');
        item.className = 'group-item history-row';
        item.setAttribute('role', 'listitem');

        var left = document.createElement('div');
        var tag = document.createElement('strong');
        tag.textContent = rel.tag_name;
        var meta = document.createElement('div');
        meta.className = 'history-row-meta';
        var relDate = formatDate(rel.published_at) || 'Published date unavailable';
        var relDownloads = countReleaseDownloads(rel);
        meta.textContent = relDownloads !== null
          ? relDate + ' · ' + formatDownloads(relDownloads)
          : relDate;
        left.appendChild(tag);
        left.appendChild(meta);

        var link = document.createElement('a');
        link.className = 'btn btn-tonal btn-morph';
        link.href = rel.html_url;
        link.rel = 'noopener noreferrer';
        link.textContent = 'View release';

        item.appendChild(left);
        item.appendChild(link);
        historyList.appendChild(item);
      });
      recentWrap.hidden = false;
    } else {
      recentWrap.hidden = true;
    }

    setReleaseView('ready');
  }

  function buildFallbackNotice(isRateLimit, releases) {
    var published = Array.isArray(releases)
      ? releases.filter(function (r) { return r && !r.draft; })
      : [];
    var latest = published.find(function (r) { return !r.prerelease; }) || published[0];
    var tag = latest && latest.tag_name ? ' ' + latest.tag_name : '';
    var prefix = isRateLimit
      ? 'GitHub API rate limit reached for this network; showing synced' + tag + ' release snapshot.'
      : 'Live GitHub API check unavailable; showing synced' + tag + ' release snapshot.';
    return prefix + ' Direct download links below remain active.';
  }

  function loadSnapshotFallback(isRateLimit) {
    fetch('releases.json', { cache: 'no-cache' })
      .then(function (resp) {
        if (!resp.ok) throw new Error('Snapshot unavailable');
        return resp.json();
      })
      .then(function (data) {
        renderReleases(data, buildFallbackNotice(isRateLimit, data));
      })
      .catch(function () {
        renderReleases(FALLBACK_RELEASES, buildFallbackNotice(isRateLimit, FALLBACK_RELEASES));
      });
  }

  function fetchReleases(bypassCache) {
    if (!bypassCache) {
      var cached = readCachedReleases();
      if (cached && cached.length > 0) {
        renderReleases(cached, null);
        return;
      }
    }

    setReleaseView('loading');
    heroReleaseValue.textContent = 'Checking GitHub releases';

    var controller = typeof AbortController !== 'undefined' ? new AbortController() : null;
    var timer = controller ? setTimeout(function () { controller.abort(); }, 6000) : null;

    fetch('https://api.github.com/repos/nhAsif/sipster/releases?per_page=6', {
      cache: 'no-cache',
      headers: { Accept: 'application/vnd.github+json' },
      signal: controller ? controller.signal : undefined
    })
      .then(function (response) {
        if (timer) clearTimeout(timer);
        if (response.status === 403 || response.status === 429) {
          throw new Error('RATE_LIMIT');
        }
        if (!response.ok) {
          throw new Error('HTTP ' + response.status);
        }
        return response.json();
      })
      .then(function (releases) {
        writeCachedReleases(releases);
        renderReleases(releases, null);
      })
      .catch(function (err) {
        if (timer) clearTimeout(timer);
        loadSnapshotFallback(Boolean(err && err.message === 'RATE_LIMIT'));
      });
  }

  historyToggle.addEventListener('click', function () {
    var expanded = historyToggle.getAttribute('aria-expanded') === 'true';
    historyToggle.setAttribute('aria-expanded', String(!expanded));
    historyPanel.hidden = expanded;
    historyLabel.textContent = expanded ? 'Show' : 'Hide';
  });

  if (retryLiveBtn) {
    retryLiveBtn.addEventListener('click', function () {
      fetchReleases(true);
    });
  }
  document.getElementById('retry-releases').addEventListener('click', function () {
    fetchReleases(true);
  });
  fetchReleases(false);

  // =========================================================================
  // Rust Core Highlight: Packet-Flow Pipeline, Spotlight & Code Explorer
  // =========================================================================

  var PIPE_INFO = {
    ui: {
      title: 'Compose UI & ViewModel',
      body: 'Renders Material 3 Expressive screens on Android and Desktop from one shared Kotlin Multiplatform module, sending user intents (placeCall, setHold, sendDtmf) via StateFlow.'
    },
    uniffi: {
      title: 'UniFFI Bridge (uniffi 0.33.0)',
      body: 'Auto-generated Kotlin-to-Rust bindings expose SipCore methods and foreign SipEventListener callbacks safely across JNI (Android) and JNA (Linux, Windows, macOS).'
    },
    rust: {
      title: 'sipster-core (Rust)',
      body: 'Runs a dedicated multi-threaded tokio runtime driving sipral 1.3.2 SIP signaling, RFC 5389 STUN discovery, 5-packet SSRC filtering, DTMF, hold/transfer, and WAV recording from one compiled native binary.'
    },
    io: {
      title: 'Audio & Network I/O',
      body: 'Streams 20 ms PCM frames through Android AudioRecord/AudioTrack (with hardware AEC/NS) or Desktop cpal 0.18.2 (ALSA, WASAPI, CoreAudio) alongside UDP/TCP SIP and RTP sockets.'
    }
  };

  var pipeBtns = Array.prototype.slice.call(document.querySelectorAll('[data-pipe]'));
  var pipeDetail = document.getElementById('pipeline-detail');

  function selectPipeNode(key) {
    var info = PIPE_INFO[key] || PIPE_INFO.rust;
    pipeBtns.forEach(function (btn) {
      btn.setAttribute('aria-pressed', String(btn.dataset.pipe === key));
    });
    if (pipeDetail) {
      pipeDetail.innerHTML = '';
      var strong = document.createElement('strong');
      strong.textContent = info.title + ': ';
      pipeDetail.appendChild(strong);
      pipeDetail.appendChild(document.createTextNode(info.body));
      if (!prefersReducedMotion) {
        pipeDetail.classList.remove('pipeline-detail-swap');
        void pipeDetail.offsetWidth;
        pipeDetail.classList.add('pipeline-detail-swap');
      }
    }
  }

  pipeBtns.forEach(function (btn) {
    btn.addEventListener('click', function () {
      selectPipeNode(btn.dataset.pipe);
    });
  });

  // Subtle pointer spotlight on the flagship Rust showcase frame (desktop fine pointer only)
  document.querySelectorAll('.rust-spotlight').forEach(function (el) {
    el.addEventListener(
      'pointermove',
      function (ev) {
        if (ev.pointerType !== 'mouse' || prefersReducedMotion) return;
        var rect = el.getBoundingClientRect();
        var x = ((ev.clientX - rect.left) / Math.max(1, rect.width)) * 100;
        var y = ((ev.clientY - rect.top) / Math.max(1, rect.height)) * 100;
        el.style.setProperty('--spot-x', x.toFixed(1) + '%');
        el.style.setProperty('--spot-y', y.toFixed(1) + '%');
      },
      { passive: true }
    );
  });

  // Verbatim excerpts from rust-core/
  var RUST_FILES = {
    engine: {
      lang: 'rust',
      startLine: 122,
      path: 'rust-core/src/engine.rs:122-167',
      url: 'https://github.com/nhAsif/sipster/blob/main/rust-core/src/engine.rs#L122-L167',
      desc: 'Foreign RTP SSRC filter preventing jitter-buffer thrashing between streams.',
      code: [
        '/// Switches active SSRC only after `SSRC_SWITCH_STREAK` consecutive packets.',
        'struct RtpSsrcFilter {',
        '    active_ssrc: Option<u32>,',
        '    pending_ssrc: Option<(u32, u32)>,',
        '    ignored_foreign: u64,',
        '}',
        '',
        'impl RtpSsrcFilter {',
        '    fn accept(&mut self, ssrc: u32) -> bool {',
        '        match self.active_ssrc {',
        '            None => {',
        '                self.active_ssrc = Some(ssrc);',
        '                true',
        '            }',
        '            Some(active) if active == ssrc => {',
        '                self.pending_ssrc = None;',
        '                true',
        '            }',
        '            Some(_) => {',
        '                let streak = match self.pending_ssrc {',
        '                    Some((pending, count)) if pending == ssrc => count + 1,',
        '                    _ => 1,',
        '                };',
        '                if streak >= SSRC_SWITCH_STREAK {',
        '                    self.active_ssrc = Some(ssrc);',
        '                    self.pending_ssrc = None;',
        '                    true',
        '                } else {',
        '                    self.pending_ssrc = Some((ssrc, streak));',
        '                    self.ignored_foreign += 1;',
        '                    false',
        '                }',
        '            }',
        '        }',
        '    }',
        '}'
      ].join('\n')
    },
    lib: {
      lang: 'rust',
      startLine: 34,
      path: 'rust-core/src/lib.rs:34-97',
      url: 'https://github.com/nhAsif/sipster/blob/main/rust-core/src/lib.rs#L34-L97',
      desc: 'UniFFI-exported SipCore facade shared across Android and Desktop Kotlin.',
      code: [
        '#[derive(uniffi::Object)]',
        'pub struct SipCore {',
        '    handle: EngineHandle,',
        '}',
        '',
        '#[uniffi::export]',
        'impl SipCore {',
        '    #[uniffi::constructor]',
        '    pub fn new(listener: Arc<dyn SipEventListener>) -> Result<Arc<Self>, SipError> {',
        '        let handle = EngineHandle::start(listener)',
        '            .map_err(|reason| SipError::InitFailed { reason })?;',
        '        Ok(Arc::new(Self { handle }))',
        '    }',
        '',
        '    pub fn configure_and_register(&self, config: SipAccountConfig) {',
        '        self.handle.send(EngineCmd::ConfigureAndRegister(config));',
        '    }',
        '',
        '    pub fn place_call(&self, target: String) {',
        '        self.handle.send(EngineCmd::PlaceCall(target));',
        '    }',
        '',
        '    pub fn transfer_call(&self, target: String) {',
        '        self.handle.send(EngineCmd::Transfer(target));',
        '    }',
        '',
        '    pub fn send_dtmf(&self, digits: String) {',
        '        self.handle.send(EngineCmd::SendDtmf(digits));',
        '    }',
        '',
        '    pub fn set_muted(&self, muted: bool) {',
        '        self.handle.set_muted(muted);',
        '    }',
        '}'
      ].join('\n')
    },
    stun: {
      lang: 'rust',
      startLine: 19,
      path: 'rust-core/src/stun.rs:19-66',
      url: 'https://github.com/nhAsif/sipster/blob/main/rust-core/src/stun.rs#L19-L66',
      desc: 'RFC 5389 STUN Binding Request builder and XOR-MAPPED-ADDRESS response parser.',
      code: [
        '/// Builds a Binding Request and returns it with the transaction ID to match.',
        'pub fn binding_request() -> ([u8; HEADER_LEN], [u8; TRANSACTION_LEN]) {',
        '    let mut transaction = [0u8; TRANSACTION_LEN];',
        '    rand::thread_rng().fill(&mut transaction);',
        '    (encode_request(&transaction), transaction)',
        '}',
        '',
        '/// Prefers `XOR-MAPPED-ADDRESS` and falls back to `MAPPED-ADDRESS`.',
        'pub fn parse_response(data: &[u8], transaction: &[u8; TRANSACTION_LEN]) -> Option<SocketAddr> {',
        '    if data.len() < HEADER_LEN {',
        '        return None;',
        '    }',
        '    if u16::from_be_bytes([data[0], data[1]]) != BINDING_RESPONSE {',
        '        return None;',
        '    }',
        '    if u32::from_be_bytes([data[4], data[5], data[6], data[7]]) != MAGIC_COOKIE {',
        '        return None;',
        '    }',
        '    if &data[8..HEADER_LEN] != transaction.as_slice() {',
        '        return None;',
        '    }',
        '    // Attributes are padded to the next 4-byte boundary.',
        '    decode_attributes(data, transaction)',
        '}'
      ].join('\n')
    },
    audio: {
      lang: 'rust',
      startLine: 84,
      path: 'rust-core/src/audio.rs:84-108',
      url: 'https://github.com/nhAsif/sipster/blob/main/rust-core/src/audio.rs#L84-L108',
      desc: 'Dual-tone 400 Hz + 450 Hz telephony ringback generator with 10 ms fade edges.',
      code: [
        '/// Generates a dual-tone telephony ringback ("boop-boop") PCM16 frame:',
        '/// 400 Hz + 450 Hz, 0.4 s ON / 0.2 s OFF / 0.4 s ON / 2.0 s OFF.',
        '#[cfg(any(not(target_os = "android"), test))]',
        'pub fn fill_ringback_frame(out: &mut [i16], sample_offset: u64, sample_rate: u32) {',
        '    use std::f64::consts::PI;',
        '',
        '    const FREQ_LOW_HZ: f64 = 400.0;',
        '    const FREQ_HIGH_HZ: f64 = 450.0;',
        '    const TONE_AMPLITUDE: f64 = 6_500.0;',
        '',
        '    const CYCLE_MS: u64 = 3_000;',
        '    const FIRST_BURST_END_MS: u64 = 400;',
        '    const SECOND_BURST_START_MS: u64 = 600;',
        '    const SECOND_BURST_END_MS: u64 = 1_000;',
        '    const FADE_MS: u64 = 10;',
        '',
        '    if out.is_empty() || sample_rate == 0 {',
        '        return;',
        '    }',
        '    // Applies linear 10 ms fade-in/out envelope to prevent clicks.',
        '}'
      ].join('\n')
    },
    cargo: {
      lang: 'toml',
      startLine: 1,
      path: 'rust-core/Cargo.toml:1-33',
      url: 'https://github.com/nhAsif/sipster/blob/main/rust-core/Cargo.toml',
      desc: 'Compact size-optimized release profile with LTO, single codegen unit, and stripped symbols.',
      code: [
        '[package]',
        'name = "sipster-core"',
        'version = "0.1.0"',
        'edition = "2024"',
        'publish = false',
        '',
        '[dependencies]',
        'log = "0.4"',
        'rand = "0.8"',
        'sipral = { version = "1.3.2", default-features = false, features = ["opus", "stun"] }',
        'tokio = { version = "1", default-features = false, features = ["rt-multi-thread", "net", "time", "sync", "io-util", "macros"] }',
        'uniffi = { version = "0.33.0", features = ["cli"] }',
        '',
        '[target.\'cfg(not(target_os = "android"))\'.dependencies]',
        'cpal = "0.18.2"',
        '',
        '[profile.release]',
        'opt-level = "z"',
        'lto = true',
        'codegen-units = 1',
        'strip = true',
        'panic = "abort"'
      ].join('\n')
    }
  };

  var RUST_KEYWORDS = /^(pub|fn|struct|impl|enum|match|if|else|let|mut|const|use|return|ref|where|for|in|while|loop|as|self|Self|dyn|true|false|Some|None|Ok|Err|mod)$/;
  var RUST_TYPES = /^(Option|Result|Arc|String|Vec|SocketAddr|EngineHandle|EngineCmd|SipCore|SipError|SipAccountConfig|SipEventListener|RtpSsrcFilter|u8|u16|u32|u64|i16|usize|f64|bool)$/;

  function appendHighlightedLine(container, line, lang) {
    if (lang === 'toml') {
      if (/^\s*#/.test(line)) {
        var c = document.createElement('span');
        c.className = 'tok-cm';
        c.textContent = line;
        container.appendChild(c);
        return;
      }
      if (/^\s*\[.*\]\s*$/.test(line)) {
        var s = document.createElement('span');
        s.className = 'tok-mac';
        s.textContent = line;
        container.appendChild(s);
        return;
      }
      var eqIdx = line.indexOf('=');
      if (eqIdx > 0) {
        var k = document.createElement('span');
        k.className = 'tok-kw';
        k.textContent = line.slice(0, eqIdx);
        container.appendChild(k);
        var rest = line.slice(eqIdx);
        rest.split(/("[^"]*")/g).forEach(function (part) {
          if (!part) return;
          if (part.charAt(0) === '"') {
            var st = document.createElement('span');
            st.className = 'tok-st';
            st.textContent = part;
            container.appendChild(st);
          } else {
            part.split(/(\b(?:true|false|\d+)\b)/g).forEach(function (sub) {
              if (!sub) return;
              if (/^(true|false)$/.test(sub)) {
                var b = document.createElement('span');
                b.className = 'tok-kw';
                b.textContent = sub;
                container.appendChild(b);
              } else if (/^\d+$/.test(sub)) {
                var n = document.createElement('span');
                n.className = 'tok-num';
                n.textContent = sub;
                container.appendChild(n);
              } else {
                container.appendChild(document.createTextNode(sub));
              }
            });
          }
        });
        return;
      }
      container.appendChild(document.createTextNode(line));
      return;
    }

    // Rust tokenizer using safe DOM nodes
    var trimmed = line.trimStart();
    if (trimmed.indexOf('//') === 0) {
      var cm = document.createElement('span');
      cm.className = 'tok-cm';
      cm.textContent = line;
      container.appendChild(cm);
      return;
    }
    if (trimmed.indexOf('#[') === 0) {
      var mac = document.createElement('span');
      mac.className = 'tok-mac';
      mac.textContent = line;
      container.appendChild(mac);
      return;
    }

    var tokenRe = /("(?:\\.|[^"\\])*"|\b\d[\d_.]*\b|\b[A-Za-z_][A-Za-z0-9_]*\b)/g;
    var lastIndex = 0;
    var m;
    while ((m = tokenRe.exec(line)) !== null) {
      if (m.index > lastIndex) {
        container.appendChild(document.createTextNode(line.slice(lastIndex, m.index)));
      }
      var tok = m[0];
      var span = document.createElement('span');
      if (tok.charAt(0) === '"') {
        span.className = 'tok-st';
      } else if (/^\d/.test(tok)) {
        span.className = 'tok-num';
      } else if (RUST_KEYWORDS.test(tok)) {
        span.className = 'tok-kw';
      } else if (RUST_TYPES.test(tok)) {
        span.className = 'tok-ty';
      } else if (line.charAt(tokenRe.lastIndex) === '(' || line.charAt(tokenRe.lastIndex) === '!') {
        span.className = 'tok-fn';
      } else {
        container.appendChild(document.createTextNode(tok));
        lastIndex = tokenRe.lastIndex;
        continue;
      }
      span.textContent = tok;
      container.appendChild(span);
      lastIndex = tokenRe.lastIndex;
    }
    if (lastIndex < line.length) {
      container.appendChild(document.createTextNode(line.slice(lastIndex)));
    }
  }

  var rustTabs = Array.prototype.slice.call(document.querySelectorAll('[data-rust-file]'));
  var rustCodeOut = document.getElementById('rust-code-output');
  var rustFileDesc = document.getElementById('rust-file-desc');
  var rustFilePath = document.getElementById('rust-file-path');
  var rustGithubLink = document.getElementById('rust-github-link');
  var rustCodePanel = document.getElementById('rust-code-panel');
  var rustCopyBtn = document.getElementById('rust-copy-btn');
  var activeRustKey = 'engine';

  function renderRustFile(key, animate) {
    var entry = RUST_FILES[key] || RUST_FILES.engine;
    activeRustKey = key;

    rustTabs.forEach(function (tab) {
      var selected = tab.dataset.rustFile === key;
      tab.setAttribute('aria-selected', String(selected));
      tab.tabIndex = selected ? 0 : -1;
      if (selected && rustCodePanel) {
        rustCodePanel.setAttribute('aria-labelledby', tab.id);
      }
    });

    if (rustFileDesc) rustFileDesc.textContent = entry.desc;
    if (rustFilePath) rustFilePath.textContent = entry.path;
    if (rustGithubLink) rustGithubLink.href = entry.url;

    if (rustCodeOut) {
      rustCodeOut.innerHTML = '';
      var lines = entry.code.split('\n');
      lines.forEach(function (lineText, i) {
        var row = document.createElement('span');
        row.className = 'rust-line';
        var ln = document.createElement('span');
        ln.className = 'rust-ln';
        ln.setAttribute('aria-hidden', 'true');
        ln.textContent = String(entry.startLine + i);
        var src = document.createElement('span');
        src.className = 'rust-src';
        appendHighlightedLine(src, lineText, entry.lang);
        row.appendChild(ln);
        row.appendChild(src);
        rustCodeOut.appendChild(row);
      });

      if (animate && !prefersReducedMotion) {
        rustCodeOut.classList.remove('rust-code-swap');
        void rustCodeOut.offsetWidth;
        rustCodeOut.classList.add('rust-code-swap');
      }
    }
  }

  rustTabs.forEach(function (tab) {
    tab.addEventListener('click', function () {
      renderRustFile(tab.dataset.rustFile, true);
    });
  });

  bindArrowTabs(rustTabs, function (tab) {
    renderRustFile(tab.dataset.rustFile, true);
  });

  if (rustCopyBtn) {
    rustCopyBtn.addEventListener('click', function () {
      var entry = RUST_FILES[activeRustKey];
      if (!entry) return;
      function markCopied() {
        rustCopyBtn.textContent = 'Copied';
        setTimeout(function () {
          rustCopyBtn.textContent = 'Copy snippet';
        }, 2000);
      }
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(entry.code).then(markCopied).catch(function () {
          fallbackCopy(entry.code, markCopied);
        });
      } else {
        fallbackCopy(entry.code, markCopied);
      }
    });
  }

  if (rustCodeOut) {
    renderRustFile('engine', false);
  }
})();
