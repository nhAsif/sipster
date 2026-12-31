(function () {
  'use strict';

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

  var themeToggle = document.getElementById('theme-toggle');
  var themeLabel = themeToggle.querySelector('.theme-label');
  var themeColorMeta = document.querySelector('meta[name="theme-color"]');

  function applyTheme(theme) {
    var next = theme === 'light' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', next);
    themeToggle.setAttribute('aria-pressed', String(next === 'light'));
    themeToggle.setAttribute(
      'aria-label',
      next === 'light' ? 'Switch to dark theme' : 'Switch to light theme'
    );
    themeLabel.textContent = next === 'light' ? 'Dark' : 'Light';
    if (themeColorMeta) {
      themeColorMeta.setAttribute('content', next === 'light' ? '#F8F9FD' : '#0D1017');
    }
    try {
      localStorage.setItem('sipster-theme', next);
    } catch (e) {}
  }

  applyTheme(document.documentElement.getAttribute('data-theme') || 'dark');

  themeToggle.addEventListener('click', function () {
    var current = document.documentElement.getAttribute('data-theme');
    applyTheme(current === 'light' ? 'dark' : 'light');
  });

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

  function renderStage(item) {
    activeSrc = item.src;
    stageImage.src = item.src;
    stageImage.alt = item.title + ': ' + item.desc;
    stageTitle.textContent = item.title;
    stageGroup.textContent = item.group;
    stageDesc.textContent = item.desc;

    var buttons = thumbList.querySelectorAll('.thumb-btn');
    buttons.forEach(function (btn) {
      btn.setAttribute('aria-current', btn.dataset.src === item.src ? 'true' : 'false');
    });
  }

  function renderCategory(category) {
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
        renderStage(item);
      });
      thumbList.appendChild(btn);
    });

    renderStage(items[0]);
  }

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

  categoryTabs.forEach(function (tab) {
    tab.addEventListener('click', function () {
      renderCategory(tab.dataset.category);
    });
  });

  bindArrowTabs(categoryTabs, function (tab) {
    renderCategory(tab.dataset.category);
  });

  renderCategory(activeCategory);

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
    });
  });

  // Install tab switcher (Prebuilt Releases vs Build From Source)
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

  // Live GitHub Releases data view with loading, empty, and error states
  var heroReleaseValue = document.getElementById('hero-release-value');
  var stateLoading = document.getElementById('release-state-loading');
  var stateError = document.getElementById('release-state-error');
  var stateEmpty = document.getElementById('release-state-empty');
  var errorMsg = document.getElementById('release-error-msg');
  var releaseContent = document.getElementById('release-content');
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
    if (lower.endsWith('.apk')) return 'Android APK (arm64-v8a)';
    if (lower.endsWith('.jar')) return 'Linux Desktop uber-JAR (x64)';
    if (lower.endsWith('.exe')) return 'Windows Setup Installer (x64)';
    if (lower.indexOf('sha256') >= 0) return 'SHA-256 Checksums';
    return 'Release Asset';
  }

  function setReleaseView(state) {
    stateLoading.hidden = state !== 'loading';
    stateError.hidden = state !== 'error';
    stateEmpty.hidden = state !== 'empty';
    releaseContent.hidden = state !== 'ready';
  }

  function fetchReleases() {
    setReleaseView('loading');
    heroReleaseValue.textContent = 'Checking GitHub releases';

    fetch('https://api.github.com/repos/nhAsif/sipster/releases?per_page=6', {
      headers: { Accept: 'application/vnd.github+json' }
    })
      .then(function (response) {
        if (!response.ok) {
          throw new Error('GitHub API responded with HTTP ' + response.status + '.');
        }
        return response.json();
      })
      .then(function (releases) {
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

        releaseTitle.textContent = latest.name || latest.tag_name;
        releaseMeta.textContent = 'Tag ' + latest.tag_name + (dateLabel ? ', published ' + dateLabel : '');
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
            var row = document.createElement('div');
            row.className = 'group-item asset-row';
            row.setAttribute('role', 'listitem');

            var info = document.createElement('div');
            info.className = 'asset-info';

            var title = document.createElement('div');
            title.className = 'asset-title';
            title.textContent = describeAsset(asset.name);

            var file = document.createElement('div');
            file.className = 'asset-file';
            file.textContent = asset.name;

            var size = document.createElement('div');
            size.className = 'asset-size';
            size.textContent = formatBytes(asset.size);

            info.appendChild(title);
            info.appendChild(file);
            info.appendChild(size);

            var link = document.createElement('a');
            link.className = asset.name.toLowerCase().endsWith('.apk') ? 'btn btn-primary' : 'btn btn-tonal';
            link.href = asset.browser_download_url;
            link.rel = 'noopener noreferrer';
            link.textContent = asset.name.toLowerCase().indexOf('sha256') >= 0 ? 'View checksums' : 'Download';

            row.appendChild(info);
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
            meta.textContent = formatDate(rel.published_at) || 'Published date unavailable';
            left.appendChild(tag);
            left.appendChild(meta);

            var link = document.createElement('a');
            link.className = 'btn btn-tonal';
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
      })
      .catch(function (err) {
        heroReleaseValue.textContent = 'See GitHub releases';
        errorMsg.textContent = (err && err.message ? err.message + ' ' : '') + 'Retry, or open the releases page directly on GitHub.';
        setReleaseView('error');
      });
  }

  historyToggle.addEventListener('click', function () {
    var expanded = historyToggle.getAttribute('aria-expanded') === 'true';
    historyToggle.setAttribute('aria-expanded', String(!expanded));
    historyPanel.hidden = expanded;
    historyLabel.textContent = expanded ? 'Show' : 'Hide';
  });

  document.getElementById('retry-releases').addEventListener('click', fetchReleases);
  fetchReleases();
})();
