(function () {
  var LOOKS = [
    { id: 'aurora',   label: 'Aurora',   tone: 'dark',  swatch: 'linear-gradient(135deg,#5B4BFF,#13B8D6,#D9468F)' },
    { id: 'lagoon',   label: 'Lagoon',   tone: 'light', swatch: 'linear-gradient(135deg,#0E8F82,#7EE3D0,#9CC9FF)' },
    { id: 'daylight', label: 'Daylight', tone: 'light', swatch: 'linear-gradient(135deg,#4F46E5,#9FB4FF,#FFC2DD)' },
    { id: 'sunset',   label: 'Sunset',   tone: 'dark',  swatch: 'linear-gradient(135deg,#FF6A3D,#C2337A,#6D3CE0)' },
    { id: 'graphite', label: 'Graphite', tone: 'dark',  swatch: 'linear-gradient(135deg,#0A84FF,#2B3A55,#3A3F48)' }
  ];

  function applyLook(id) {
    var look = LOOKS.find(function (l) { return l.id === id; }) || LOOKS[0];
    document.documentElement.setAttribute('data-ga-look', look.id);
    if (look.tone === 'dark') {
      document.documentElement.classList.add('dark');
      try { localStorage.setItem('admin_theme', 'dark'); } catch (e) {}
    } else {
      document.documentElement.classList.remove('dark');
      try { localStorage.setItem('admin_theme', 'light'); } catch (e) {}
    }
    try { localStorage.setItem('ga_look', look.id); } catch (e) {}

    var bar = document.getElementById('ga-look-switcher');
    if (bar) {
      bar.querySelectorAll('button').forEach(function (btn) {
        btn.classList.toggle('is-active', btn.getAttribute('data-look') === look.id);
      });
    }
  }

  var saved = 'aurora';
  try { saved = localStorage.getItem('ga_look') || 'aurora'; } catch (e) {}
  applyLook(saved);

  function mountSwitcher() {
    if (document.getElementById('ga-look-switcher')) return;
    var bar = document.createElement('div');
    bar.id = 'ga-look-switcher';
    bar.setAttribute('title', 'تبديل المظهر الزجاجي');
    LOOKS.forEach(function (look) {
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.setAttribute('data-look', look.id);
      btn.setAttribute('aria-label', look.label);
      btn.setAttribute('title', look.label);
      btn.style.background = look.swatch;
      if (look.id === saved) btn.classList.add('is-active');
      btn.addEventListener('click', function () { applyLook(look.id); });
      bar.appendChild(btn);
    });
    document.body.appendChild(bar);
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', mountSwitcher);
  } else {
    mountSwitcher();
  }
})();
