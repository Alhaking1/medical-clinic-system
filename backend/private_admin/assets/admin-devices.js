(function () {
  function detectDevice(ua) {
    ua = String(ua || '');
    var model = '';
    var mAndroid = ua.match(/Android\s[\d.]+;\s*([^;)]+?)(?:\sBuild\/|\))/i);
    if (mAndroid && mAndroid[1] && mAndroid[1].trim() !== 'K') {
      model = mAndroid[1].trim();
    } else if (/iPhone/i.test(ua)) {
      model = 'iPhone';
    } else if (/iPad/i.test(ua)) {
      model = 'iPad';
    } else if (/Windows NT 10\.0/i.test(ua)) {
      model = 'Windows 10/11';
    } else if (/Windows/i.test(ua)) {
      model = 'Windows PC';
    } else if (/Macintosh|Mac OS X/i.test(ua)) {
      model = 'Mac';
    } else if (/Android/i.test(ua)) {
      model = 'هاتف Android';
    } else if (/Linux/i.test(ua)) {
      model = 'Linux';
    } else {
      model = 'جهاز';
    }
    var br = '';
    if (/Edg\//i.test(ua)) br = 'Edge';
    else if (/SamsungBrowser\//i.test(ua)) br = 'Samsung';
    else if (/OPR\//i.test(ua)) br = 'Opera';
    else if (/Chrome\//i.test(ua)) br = 'Chrome';
    else if (/Safari\//i.test(ua) && !/Chrome/i.test(ua)) br = 'Safari';
    else if (/Firefox\//i.test(ua)) br = 'Firefox';
    return br ? model + ' · ' + br : model;
  }

  function fmtDate(iso) {
    if (!iso) return '—';
    try {
      var d = new Date(iso);
      return d.toLocaleString('ar-YE', { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' });
    } catch (e) {
      return String(iso).slice(0, 16);
    }
  }

  function authHeaders() {
    var token = '';
    try { token = localStorage.getItem('admin_token') || ''; } catch (e) {}
    return {
      'Content-Type': 'application/json',
      Authorization: token ? 'Bearer ' + token : '',
    };
  }

  function injectStyles() {
    if (document.getElementById('tb-dev-styles')) return;
    var st = document.createElement('style');
    st.id = 'tb-dev-styles';
    st.textContent = [
      '#tb-dev-trigger{position:fixed;bottom:16px;left:174px;z-index:9998;display:none;align-items:center;gap:6px;padding:7px 12px;border-radius:999px;border:0;cursor:pointer;font-family:inherit;font-size:12px;font-weight:700;color:var(--ga-ink);background:var(--ga-glass-strong);backdrop-filter:blur(24px) saturate(180%);-webkit-backdrop-filter:blur(24px) saturate(180%);box-shadow:inset 0 1px 0 var(--ga-edge),inset 0 0 0 1px var(--ga-rim),0 14px 30px -12px var(--ga-shadow);}',
      '#tb-dev-trigger:hover{filter:brightness(1.08);}',
      '#tb-dev-modal-bg{position:fixed;inset:0;z-index:10020;display:none;align-items:center;justify-content:center;padding:16px;background:rgba(2,6,23,.52);backdrop-filter:blur(4px);-webkit-backdrop-filter:blur(4px);}',
      '#tb-dev-modal-bg.open{display:flex;}',
      '#tb-dev-modal{width:100%;max-width:540px;max-height:82vh;display:flex;flex-direction:column;border-radius:22px;overflow:hidden;background:var(--ga-glass-strong);backdrop-filter:blur(34px) saturate(180%);-webkit-backdrop-filter:blur(34px) saturate(180%);color:var(--ga-ink);box-shadow:inset 0 1px 0 var(--ga-edge),inset 0 0 0 1px var(--ga-rim),0 28px 60px -20px var(--ga-shadow);direction:rtl;font-family:inherit;}',
      '#tb-dev-head{display:flex;align-items:center;justify-content:space-between;padding:14px 18px;border-bottom:1px solid var(--ga-line);}',
      '#tb-dev-head h3{margin:0;font-size:15px;font-weight:800;color:var(--ga-ink);display:flex;align-items:center;gap:8px;}',
      '#tb-dev-close{border:0;background:var(--ga-well);color:var(--ga-ink);width:32px;height:32px;border-radius:10px;cursor:pointer;font-size:16px;font-weight:700;}',
      '#tb-dev-body{padding:14px;overflow-y:auto;display:flex;flex-direction:column;gap:10px;}',
      '.tb-dev-card{display:flex;flex-direction:column;gap:10px;padding:12px 14px;border-radius:16px;background:var(--ga-well);border:1px solid var(--ga-line);}',
      '.tb-dev-top{display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;}',
      '.tb-dev-title{font-size:13.5px;font-weight:800;color:var(--ga-ink);}',
      '.tb-dev-meta{font-size:11.5px;color:var(--ga-ink2);}',
      '.tb-dev-badges{display:flex;align-items:center;gap:6px;flex-wrap:wrap;}',
      '.tb-badge{padding:2px 9px;border-radius:999px;font-size:11px;font-weight:700;}',
      '.tb-badge-on{background:color-mix(in srgb,var(--ga-up) 18%,transparent);color:var(--ga-up);border:1px solid color-mix(in srgb,var(--ga-up) 35%,transparent);}',
      '.tb-badge-off{background:color-mix(in srgb,var(--ga-down) 18%,transparent);color:var(--ga-down);border:1px solid color-mix(in srgb,var(--ga-down) 35%,transparent);}',
      '.tb-badge-me{background:color-mix(in srgb,var(--ga-accent) 20%,transparent);color:var(--ga-accent);border:1px solid color-mix(in srgb,var(--ga-accent) 40%,transparent);}',
      '.tb-dev-actions{display:flex;align-items:center;gap:8px;flex-wrap:wrap;}',
      '.tb-dev-btn{border:0;border-radius:10px;padding:7px 12px;font-size:12px;font-weight:700;cursor:pointer;font-family:inherit;transition:filter .15s;}',
      '.tb-dev-btn:hover{filter:brightness(1.08);}',
      '.tb-btn-disable{background:color-mix(in srgb,var(--ga-accent4) 22%,transparent);color:var(--ga-accent4);border:1px solid color-mix(in srgb,var(--ga-accent4) 38%,transparent);}',
      '.tb-btn-enable{background:color-mix(in srgb,var(--ga-up) 22%,transparent);color:var(--ga-up);border:1px solid color-mix(in srgb,var(--ga-up) 38%,transparent);}',
      '.tb-btn-rename{background:color-mix(in srgb,var(--ga-accent2) 20%,transparent);color:var(--ga-accent2);border:1px solid color-mix(in srgb,var(--ga-accent2) 38%,transparent);}',
      '.tb-btn-del{background:color-mix(in srgb,var(--ga-down) 20%,transparent);color:var(--ga-down);border:1px solid color-mix(in srgb,var(--ga-down) 38%,transparent);}',
      '@media(max-width:768px){#tb-dev-trigger{bottom:54px;left:10px;padding:6px 10px;font-size:11.5px;}}'
    ].join('');
    document.head.appendChild(st);
  }

  function renderDevices(list, body) {
    body.innerHTML = '';
    if (!list.length) {
      body.innerHTML = '<div style="text-align:center;padding:24px;color:var(--ga-ink2);font-size:13px;">لا توجد أجهزة مسجّلة</div>';
      return;
    }
    list.forEach(function (d) {
      var card = document.createElement('div');
      card.className = 'tb-dev-card';

      var top = document.createElement('div');
      top.className = 'tb-dev-top';
      var info = document.createElement('div');
      var displayName = d.device_label && d.device_label !== 'Authorized Device' ? d.device_label : detectDevice(d.user_agent);
      info.innerHTML =
        '<div class="tb-dev-title">' + displayName + ' <span style="opacity:.55;font-weight:600;font-size:11.5px;">#' + d.id + '</span></div>' +
        '<div class="tb-dev-meta">' + detectDevice(d.user_agent) + ' · آخر نشاط: ' + fmtDate(d.last_seen_at || d.created_at) + (d.ip_address ? ' · ' + d.ip_address : '') + '</div>';

      var badges = document.createElement('div');
      badges.className = 'tb-dev-badges';
      if (d.is_current) {
        var me = document.createElement('span');
        me.className = 'tb-badge tb-badge-me';
        me.textContent = 'هذا الجهاز';
        badges.appendChild(me);
      }
      var st = document.createElement('span');
      st.className = 'tb-badge ' + (d.is_active ? 'tb-badge-on' : 'tb-badge-off');
      st.textContent = d.is_active ? 'نشط' : 'معطّل';
      badges.appendChild(st);

      top.appendChild(info);
      top.appendChild(badges);
      card.appendChild(top);

      var actions = document.createElement('div');
      actions.className = 'tb-dev-actions';

      var renameBtn = document.createElement('button');
      renameBtn.type = 'button';
      renameBtn.className = 'tb-dev-btn tb-btn-rename';
      renameBtn.textContent = 'تسمية';
      renameBtn.addEventListener('click', async function () {
        var nextName = prompt('أدخل اسماً لهذا الجهاز:', d.device_label || '');
        if (!nextName || !nextName.trim()) return;
        renameBtn.disabled = true;
        try {
          var res = await fetch('/api/v1/admin/devices/' + d.id, {
            method: 'PATCH',
            headers: authHeaders(),
            body: JSON.stringify({ device_label: nextName.trim() }),
          });
          var data = await res.json();
          if (!res.ok || !data.success) throw new Error(data.message || 'فشل الحفظ');
          loadDevices(body);
        } catch (err) {
          alert(err.message || 'تعذر حفظ الاسم');
          renameBtn.disabled = false;
        }
      });

      var toggleBtn = document.createElement('button');
      toggleBtn.type = 'button';
      toggleBtn.className = 'tb-dev-btn ' + (d.is_active ? 'tb-btn-disable' : 'tb-btn-enable');
      toggleBtn.textContent = d.is_active ? 'تعطيل الجهاز' : 'تفعيل الجهاز';
      toggleBtn.addEventListener('click', async function () {
        if (d.is_current && d.is_active) {
          if (!confirm('تحذير: هذا جهازك الحالي! إذا عطّلته سيُقفل فوراً بـ 404. هل تريد المتابعة؟')) return;
        }
        toggleBtn.disabled = true;
        try {
          var res = await fetch('/api/v1/admin/devices/' + d.id + '/toggle', {
            method: 'PATCH',
            headers: authHeaders(),
          });
          var data = await res.json();
          if (!res.ok || !data.success) throw new Error(data.message || 'فشل التحديث');
          loadDevices(body);
        } catch (err) {
          alert(err.message || 'تعذر تحديث الجهاز');
          toggleBtn.disabled = false;
        }
      });

      var delBtn = document.createElement('button');
      delBtn.type = 'button';
      delBtn.className = 'tb-dev-btn tb-btn-del';
      delBtn.textContent = 'حذف';
      delBtn.addEventListener('click', async function () {
        var msg = d.is_current
          ? 'تحذير: حذف جهازك الحالي سيقفله فوراً بـ 404! متأكد؟'
          : 'حذف هذا الجهاز نهائياً؟';
        if (!confirm(msg)) return;
        delBtn.disabled = true;
        try {
          var res = await fetch('/api/v1/admin/devices/' + d.id, {
            method: 'DELETE',
            headers: authHeaders(),
          });
          var data = await res.json();
          if (!res.ok || !data.success) throw new Error(data.message || 'فشل الحذف');
          loadDevices(body);
        } catch (err) {
          alert(err.message || 'تعذر حذف الجهاز');
          delBtn.disabled = false;
        }
      });

      actions.appendChild(renameBtn);
      actions.appendChild(toggleBtn);
      actions.appendChild(delBtn);
      card.appendChild(actions);
      body.appendChild(card);
    });
  }

  async function loadDevices(body) {
    body.innerHTML = '<div style="text-align:center;padding:24px;color:var(--ga-ink2);font-size:13px;">جاري التحميل...</div>';
    try {
      var res = await fetch('/api/v1/admin/devices', { headers: authHeaders() });
      var data = await res.json();
      if (!res.ok || !data.success) throw new Error(data.message || 'تعذر التحميل');
      renderDevices(data.devices || [], body);
    } catch (err) {
      body.innerHTML = '<div style="text-align:center;padding:24px;color:var(--ga-down);font-size:13px;">' + (err.message || 'تعذر جلب الأجهزة') + '</div>';
    }
  }

  async function reportSelfModel() {
    try {
      if (!localStorage.getItem('admin_token')) return;
      if (!navigator.userAgentData || !navigator.userAgentData.getHighEntropyValues) return;
      var hints = await navigator.userAgentData.getHighEntropyValues(['model', 'platform', 'platformVersion']);
      if (!hints || (!hints.model && !hints.platform)) return;
      await fetch('/api/v1/admin/devices/self-info', {
        method: 'POST',
        headers: authHeaders(),
        body: JSON.stringify({
          model: hints.model || '',
          platform: hints.platform || '',
          platformVersion: hints.platformVersion || '',
        }),
      });
    } catch (e) {}
  }

  function mount() {
    injectStyles();
    if (document.getElementById('tb-dev-trigger')) return;
    reportSelfModel();

    var btn = document.createElement('button');
    btn.id = 'tb-dev-trigger';
    btn.type = 'button';
    btn.innerHTML = '🔐 <span>الأجهزة</span>';
    document.body.appendChild(btn);

    var bg = document.createElement('div');
    bg.id = 'tb-dev-modal-bg';
    bg.innerHTML =
      '<div id="tb-dev-modal">' +
        '<div id="tb-dev-head">' +
          '<h3>🔐 الأجهزة المصرّح بها</h3>' +
          '<button id="tb-dev-close" type="button" aria-label="إغلاق">×</button>' +
        '</div>' +
        '<div id="tb-dev-body"></div>' +
      '</div>';
    document.body.appendChild(bg);

    var body = bg.querySelector('#tb-dev-body');
    bg.querySelector('#tb-dev-close').addEventListener('click', function () {
      bg.classList.remove('open');
    });
    bg.addEventListener('click', function (e) {
      if (e.target === bg) bg.classList.remove('open');
    });
    btn.addEventListener('click', function () {
      bg.classList.add('open');
      loadDevices(body);
    });

    function syncVisibility() {
      var hasToken = false;
      try { hasToken = Boolean(localStorage.getItem('admin_token')); } catch (e) {}
      var onLogin = /\/login\/?$/.test(window.location.pathname);
      btn.style.display = hasToken && !onLogin ? 'inline-flex' : 'none';
    }

    syncVisibility();
    setInterval(syncVisibility, 1500);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', mount);
  } else {
    mount();
  }
})();
