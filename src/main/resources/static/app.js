'use strict';

// ---------- helpers ----------
// Finds the first page element matching a CSS selector.
const $ = (selector) => document.querySelector(selector);
// Escapes text before inserting it into HTML.
const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) =>
  ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
// Opens a page and replaces the current browser history entry.
const redirect = (path) => window.location.replace(path);
// Returns the dashboard path for the user's role.
const homeFor = (role) => (role === 'ADMIN' ? '/admin' : role === 'BRANCH_MANAGER' ? '/manager' : '/dashboard');
// Creates a transaction ID for a new submission.
const newId = () => 'TXN-' + Date.now().toString(36) + Math.random().toString(36).slice(2, 6).toUpperCase();
// Chooses an error message from the API response or HTTP status.
const problem = (res) => (res.data && (res.data.message || res.data.error)) || (res.status === 0 ? 'Server not reachable' : 'HTTP ' + res.status);
// Formats an amount with Indian digit grouping and two decimal places.
const money = (v) => Number(v).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
// Finds the part of the layout where each screen is drawn.
const content = () => $('#content');
let me = null;

// Shows field errors as the user edits the form or tries to submit it.
function liveValidation(rules, related = {}) {
  const root = content();
  const touched = new Set();
  // Updates a field's error message and its screen reader attributes.
  function show(id, message) {
    const field = document.getElementById(id);
    if (!field) return;
    const errorId = id + '-error';
    let error = document.getElementById(errorId);
    if (!error && message) {
      error = document.createElement('small');
      error.id = errorId;
      error.className = 'fieldError';
      error.setAttribute('aria-live', 'polite');
      const wrapper = field.closest('.passwordField, .amountField') || field;
      wrapper.insertAdjacentElement('afterend', error);
      field.setAttribute('aria-describedby', errorId);
    }
    if (error && error.textContent !== message) error.textContent = message;
    if (message) field.setAttribute('aria-invalid', 'true');
    else field.removeAttribute('aria-invalid');
  }
  // Runs the selected field rules and reports whether all of them passed.
  function check(ids = Object.keys(rules)) {
    let valid = true;
    for (const id of ids) {
      const field = document.getElementById(id);
      if (!field) continue;
      touched.add(id);
      const message = rules[id](field.value);
      show(id, message);
      if (message) valid = false;
    }
    return valid;
  }
  // Removes errors and resets the selected fields to their untouched state.
  function clear(ids = Object.keys(rules)) {
    for (const id of ids) {
      touched.delete(id);
      show(id, '');
    }
  }
  // Rechecks the edited field and any related fields already in use.
  function onEdit(event) {
    const id = event.target.id;
    if (!Object.hasOwn(rules, id)) return;
    check([id, ...(related[id] || []).filter(other => touched.has(other) || document.getElementById(other)?.value)]);
  }
  root.addEventListener('input', onEdit);
  root.addEventListener('change', onEdit);
  return { check, clear };
}

// Builds a check for missing text or text that exceeds a field's limit.
const requiredText = (label, max) => value => {
  const v = value.trim();
  if (!v) return label + ' is required';
  return v.length > max ? `Use at most ${max} characters` : '';
};
// Checks that an ID is a positive whole number JavaScript can represent exactly.
const positiveId = value => /^\d+$/.test(value.trim()) && Number.isSafeInteger(Number(value)) && Number(value) > 0
  ? '' : 'Enter a positive whole-number ID';
// Checks that an account number is present and fits the field.
const accountError = value => requiredText('Account number', 20)(value);
// Checks the amount's format, length and decimal places before submission.
function amountError(value) {
  const v = value.trim();
  if (!/^(?:\d+(?:\.\d{1,2})?|\.\d{1,2})$/.test(v)) return 'Enter a positive amount with up to two decimal places';
  if (!/[1-9]/.test(v)) return 'Amount must be greater than zero';
  if (v.split('.')[0].replace(/^0+/, '').length > 13) return 'Amount exceeds the supported limit';
  return '';
}
// Checks that the date is after 1 January 1900 and before today.
function birthDateError(value) {
  const now = new Date();
  const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
  return value && value > '1900-01-01' && value < today ? '' : 'Enter a past date after 1 January 1900';
}

// Reads and decodes a cookie value by name.
function readCookie(name) {
  const found = document.cookie.split('; ').find((c) => c.startsWith(name + '='));
  return found ? decodeURIComponent(found.substring(name.length + 1)) : '';
}

// Sends a JSON API request and handles CSRF tokens and session redirects.
async function api(url, options = {}) {
  const method = options.method || 'GET';
  const headers = { Accept: 'application/json' };
  if (options.body !== undefined) headers['Content-Type'] = 'application/json';
  if (method !== 'GET') headers['X-XSRF-TOKEN'] = readCookie('XSRF-TOKEN');
  try {
    const res = await fetch(url, {
      method, headers, body: options.body === undefined ? undefined : JSON.stringify(options.body)
    });
    let data = null;
    try { data = await res.json(); } catch (e) { /* no body */ }
    if (!options.quiet) {
      if (res.status === 401) redirect('/login');
      if (res.status === 403 && data && data.error === 'PASSWORD_CHANGE_REQUIRED') redirect('/change-password');    }
    return { status: res.status, ok: res.ok, data };
  } catch (e) {
    return { status: 0, ok: false, data: null };
  }
}

// Returns the role label shown to the user.
const roleName = (role) => ({ADMIN: 'Administrator', BRANCH_MANAGER: 'Branch manager', CUSTOMER: 'Customer'}[role] || role);
const statusValues = new Set(['SUCCESS','FAILED','REJECTED','DUPLICATE','ACTIVE','INACTIVE','FROZEN','CLOSED']);
// Formats a table value as text, a status or an amount.
function cell(key, value) {
  if (key === 'status' && statusValues.has(value)) return `<span class="status ${value}">${esc(value)}</span>`;
  if (['amount', 'balance', 'total_amount'].includes(key) && value != null) return `<span class="amount">₹ ${esc(value)}</span>`;
  return esc(value);
}
// Builds the heading and description for a workspace page.
const pageIntro = (title, subtitle) => `<div class="pageIntro"><div><p class="eyebrow">BANKING WORKSPACE</p><h1>${esc(title)}</h1><p>${esc(subtitle)}</p></div></div>`;
const loading = '<div class="loading" role="status"><span class="spinner"></span> Loading…</div>';

// Displays query results as a table or shows an empty state.
function table(rows) {
  if (!rows || rows.length === 0) return '<div class="empty"><strong>No records found</strong><p>There are no matching records to display.</p></div>';
  const columns = Object.keys(rows[0]);
  const head = columns.map((c) => `<th>${esc(c.replace(/_/g, ' '))}</th>`).join('');
  const body = rows.map((r) => '<tr>' + columns.map((c) => `<td>${cell(c, r[c])}</td>`).join('') + '</tr>').join('');
  return `<div class="tableWrap"><table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table></div>`;
}

// Builds page controls and disables them at the first and last pages.
function pagerHtml(p) {
  const pages = Math.max(1, Math.ceil(p.total / p.size));
  return `<div class="pager"><button data-page="${p.page - 1}" ${p.page <= 0 ? 'disabled' : ''}>Previous</button>
    <span>Page ${p.page + 1} of ${pages} (${p.total} rows)</span>
    <button data-page="${p.page + 1}" ${p.page + 1 >= pages ? 'disabled' : ''}>Next</button></div>`;
}

// Connects each page button to the handler for that page number.
function onPage(container, handler) {
  container.querySelectorAll('[data-page]').forEach((b) =>
    b.addEventListener('click', () => handler(Number(b.dataset.page))));
}

// Shows newly issued login details and the first-sign-in instructions.
const credentials = (lines) => `<div class="card">${lines.map(([k, v]) => `<div>${esc(k)}: <b>${esc(v)}</b></div>`).join('')}
  <p class="muted">Shown only once. The user must choose a new password at first sign-in.</p></div>`;

// ---------- layout ----------
// Builds the navigation and sign-in controls for the current user.
function layout() {
    const links = [];
    if (me) {
    links.push([homeFor(me.role), 'Dashboard']);

    if (me.role === 'BRANCH_MANAGER' || me.role === 'CUSTOMER') {
      links.push(['/transactions', 'Transactions']);
    }

    links.push(['/history', 'History'], ['/accounts', 'Accounts']);
    if (me.role === 'BRANCH_MANAGER') links.push(['/walk-in', 'Walk-in']);
    if (me.role === 'ADMIN') links.push(['/branches', 'Branches'], ['/staff', 'Staff']);
  }
  const path = location.pathname;
  const icons = {Dashboard:'▦',Transactions:'↔',History:'◷',Accounts:'▤','Walk-in':'+',Branches:'◇',Staff:'♙'};
  const nav = links.map(([href, text]) => `<a href="${href}" ${path === href ? 'class="active" aria-current="page"' : ''}><span class="navIcon" aria-hidden="true">${icons[text]}</span>${text}</a>`).join('');
  const who = me
    ? `<div class="who"><div class="avatar" aria-hidden="true">${esc(me.username.slice(0, 1).toUpperCase())}</div><div class="identity"><strong><a href="/profile">${esc(me.username)}</a></strong><small>${esc(roleName(me.role))}</small></div><a href="/change-password">Password</a><button id="logout" class="secondary">Sign out</button></div>`
    : '<div class="who"><a class="button" href="/login">Sign in</a></div>';
  const brand = `<a class="brand" href="/"><span class="brandMark" aria-hidden="true">B</span><span>Banking<span class="brandSub">TRANSACTION SYSTEM</span></span></a>`;
  $('#app').innerHTML = `<div class="shell ${me ? 'signed-in' : 'public'}"><header>${brand}${me ? '<button id="menuToggle" class="secondary menuToggle" aria-controls="navigation" aria-expanded="false">Menu</button>' : ''}${who}</header>${me ? `<aside id="navigation"><p class="navLabel">WORKSPACE</p><nav aria-label="Main navigation">${nav}</nav><div class="sideNote"><span class="onlineDot"></span> Banking workspace</div></aside>` : ''}<main id="content"></main></div>`;
  const menu = $('#menuToggle');
  if (menu) menu.addEventListener('click', () => {
    const open = menu.getAttribute('aria-expanded') !== 'true';
    menu.setAttribute('aria-expanded', String(open));
    $('#navigation').classList.toggle('open', open);
  });
  const logout = $('#logout');
  logout?.addEventListener('click', async () => {const res = await api('/api/auth/logout', {method: 'POST', quiet: true  });
    if (res.ok || res.status === 401) {
      redirect('/');
    } else {
      alert(problem(res));
    }
  });
}

// ---------- public pages ----------
// Displays the banking landing page.
function renderHome() {
  content().innerHTML = `<section class="hero"><div><p class="eyebrow">BANKING TRANSACTION SYSTEM</p><h1>Banking made clear.</h1><p>Manage accounts, move money and review transactions with an auditable record of every outcome.</p><a class="button" href="${me ? homeFor(me.role) : '/login'}">${me ? 'Open dashboard' : 'Sign in to your workspace'} <span aria-hidden="true">→</span></a></div><div class="heroArt" aria-hidden="true"><div class="heroCard"><span>TRANSACTION SYSTEM</span><strong>₹</strong><div>Deposits · Withdrawals · Transfers</div></div></div></section><div class="featureGrid"><section><span class="featureIcon">↔</span><h3>Transactions</h3><p>Deposit, withdraw and transfer money.</p></section><section><span class="featureIcon">▤</span><h3>Account management</h3><p>View balances, account status and history.</p></section><section><span class="featureIcon">▦</span><h3>Reporting</h3><p>Review transaction activity with scoped dashboards.</p></section></div>`;
}

// Displays the sign-in form and handles password visibility and submission.
function renderLogin() {
  content().innerHTML = `<section class="narrow loginPanel"><p class="eyebrow">WELCOME BACK</p><h1>Sign in</h1><p class="muted">Enter your credentials to access your banking workspace.</p>
    <label for="username">Username</label><input id="username" autocomplete="username" required>
    <label for="password">Password</label><div class="passwordField"><input id="password" type="password" autocomplete="current-password" required><button id="togglePassword" type="button" class="secondary" aria-pressed="false">Show</button></div>
    <div><button id="signin">Sign in</button></div><p id="message" class="FAILED"></p></section>`;
  const validation = liveValidation({
    // Requires a username before sign-in.
    username: value => value.trim() ? '' : 'Enter your username',
    // Requires a password before sign-in.
    password: value => value ? '' : 'Enter your password'
  });
  $('#togglePassword').addEventListener('click', () => {
    const visible = $('#password').type === 'password';
    $('#password').type = visible ? 'text' : 'password';
    $('#togglePassword').textContent = visible ? 'Hide' : 'Show';
    $('#togglePassword').setAttribute('aria-pressed', String(visible));
  });
  // Sends the credentials once and opens the landing or password-change page.
  const submit = async () => {
    if ($('#signin').disabled) return;
    if (!validation.check()) return;
    $('#signin').disabled = true;
    $('#signin').textContent = 'Signing in…';
    const res = await api('/api/auth/login', {
      method: 'POST', quiet: true, body: { username: $('#username').value, password: $('#password').value }
    });
    if (res.ok) {window.location.assign(res.data.mustChangePassword? '/change-password': '/');}
    else { $('#message').textContent = res.status === 401 ? 'Wrong username or password' : problem(res); $('#signin').disabled = false; $('#signin').textContent = 'Sign in'; }
  };
  $('#signin').addEventListener('click', submit);
  $('#password').addEventListener('keydown', (e) => { if (e.key === 'Enter') submit(); });
}
// Loads the signed-in user's personal or branch details.
async function renderProfile() {
  content().innerHTML = `
    ${pageIntro('My Profile', 'View your personal and account details.')}
    <section class="narrow">
      <div id="profile">${loading}</div>
    </section>`;

  const res = await api('/api/me/profile');

  if (!res.ok) {
    $('#profile').innerHTML =
        `<p class="FAILED">${esc(problem(res))}</p>`;
    return;
  }

  const p = res.data;

  const fields = [
    ['Username', p.username],
    ['Role', roleName(p.role)]
  ];

  if (p.role === 'CUSTOMER') {
    fields.push(
        ['Customer ID', p.customer_id],
        ['Full name', `${p.first_name} ${p.last_name}`],
        ['Email', p.email],
        ['Phone number', p.phone_number],
        ['Date of birth', p.date_of_birth],
        ['Address', p.address]
    );
  }

  if (p.role === 'BRANCH_MANAGER') {
    fields.push(
        ['Branch ID', p.branch_id],
        ['Branch name', p.branch_name],
        ['IFSC code', p.ifsc_code],
        ['City', p.city],
        ['State', p.state]
    );
  }

  $('#profile').innerHTML = `
    <dl class="profileDetails">
      ${fields.map(([label, value]) =>
      `<dt>${esc(label)}</dt><dd>${esc(value)}</dd>`
  ).join('')}
    </dl>
    <a class="button secondary" href="/change-password">
      Change password
    </a>`;
}
// Displays the password form and submits a validated replacement.
function renderChangePassword() {
  content().innerHTML = `<section class="narrow"><h2>Change password</h2>
    <p class="muted">8 to 72 characters, with a letter and a digit.</p>
    <label for="current">Current password</label><input id="current" type="password">
    <label for="next">New password</label><input id="next" type="password">
    <label for="again">New password again</label><input id="again" type="password">
    <div><button id="save">Save password</button></div><p id="message" class="FAILED"></p></section>`;
  const validation = liveValidation({
    // Requires the current password to authorize a change.
    current: value => value ? '' : 'Enter your current password',
    // Checks the length and characters of the replacement and rejects reuse.
    next: value => {
      if (value.length < 8 || value.length > 72) return 'Use 8 to 72 characters';
      if (!/\p{L}/u.test(value) || !/\p{Nd}/u.test(value)) return 'Include a letter and a digit';
      return value === $('#current').value ? 'Choose a different password' : '';
    },
    // Checks that the confirmation matches the new password.
    again: value => !value ? 'Confirm your new password' : value !== $('#next').value ? 'Passwords do not match' : ''
  }, {current: ['next'], next: ['again']});
  $('#save').addEventListener('click', async () => {
    if (!validation.check()) return;
    const res = await api('/api/auth/password', {
      method: 'POST', body: { currentPassword: $('#current').value, newPassword: $('#next').value }
    });
    if (res.ok) redirect(homeFor(res.data.role));
    else $('#message').textContent = problem(res);  });
}

// ---------- dashboards ----------
// Loads the customer's accounts and ten most recent transactions.
async function renderCustomerDashboard() {
  content().innerHTML = `${pageIntro('My dashboard', 'Your accounts and recent activity in one place.')}<div class="quickActions"><a class="button" href="/transactions">New transaction →</a><a class="button secondary" href="/history">View history</a></div><section><h2>My accounts</h2><div id="accounts">${loading}</div></section><section><h2>Latest transactions</h2><div id="latest">${loading}</div></section>`;
  const [accounts, history] = await Promise.all([
    api('/api/accounts?size=50'),
    api('/api/reports/customer-history/' + me.customerId + '?size=10')
  ]);
  $('#accounts').innerHTML = accounts.ok ? table(accounts.data.rows) : `<p class="FAILED">${esc(problem(accounts))}</p>`;
  $('#latest').innerHTML = history.ok ? table(history.data.rows) : `<p class="FAILED">${esc(problem(history))}</p>`;
}

// Shows totals and reports for the manager's branch or the whole bank.
async function renderStaffDashboard() {
  const scope = me.role === 'ADMIN' ? 'bank-wide' : 'own branch';
  content().innerHTML = `<div class="dashboardHead">${pageIntro('Overview', `Reporting and transaction activity · ${scope}`)}<button class="secondary" id="refreshDashboard">↻ Refresh</button></div>
    <div class="tiles" id="tiles">${loading}</div>
    <div id="reportPanel">${loading}</div>`;
  $('#refreshDashboard').addEventListener('click', () => location.reload());
  const res = await api('/api/reports/dashboard');
  if (!res.ok) {
    $('#tiles').innerHTML = `<p class="FAILED">${esc(problem(res))}</p>`;
    $('#reportPanel').replaceChildren();
    return;
  }
  const d = res.data;
  $('#tiles').innerHTML = [
    ['Customers', Number(d.customers).toLocaleString('en-IN')],
    ['Accounts', Number(d.accounts).toLocaleString('en-IN')],
    ['Total balance', '₹ ' + money(d.totalBalance)],
    ['Transactions', Number(d.transactions).toLocaleString('en-IN')]
  ].map(([label, value]) => `<div class="tile"><div class="tileLabel">${label}</div><div class="tileValue">${esc(value)}</div><div class="tileAccent"></div></div>`).join('');
  renderReportPanel(d);
}

// Builds the report picker and displays the selected report.
function renderReportPanel(d) {
  const base = '/api/reports/';
  const reports = [
    { title: 'Daily deposits and withdrawals', description: 'Last 15 days', kind: 'overviewDaily', data: d.daily, chartOnly: true },
    { title: 'Transaction types', description: 'Successful transactions by type', kind: 'types', data: d.byType },
    { title: 'Transaction outcomes', description: 'Transaction results by status', kind: 'outcomes', data: d.byOutcome },
    { title: 'Top 10 accounts by volume', path: 'top-accounts', kind: 'accounts' },
    { title: 'Failed and rejected requests', path: 'failures-by-reason', kind: 'failures' },
    { title: 'Daily transaction amount by type', path: 'daily-amount', kind: 'daily' },
    { title: 'Accounts with more than N transactions', path: 'busy-accounts', kind: 'accounts', field: 'n', input: '<label for="n">Minimum transaction count</label><input id="n" type="number" min="0" max="2147483647" step="1" value="100" required>' },
    { title: 'Account transaction history', path: 'account-history/', field: 'reportAccount', input: '<label for="reportAccount">Account number</label><input id="reportAccount" maxlength="20" required>', paged: true },
    { title: 'Transaction audit records', path: 'audit', paged: true }
  ];
  $('#reportPanel').innerHTML = `<div class="reportWorkspace">
    <section class="reportMenu"><h2>Reports and analytics</h2>
      <div class="reportList">${reports.map((r, i) => `<button type="button" class="secondary reportChoice" data-report="${i}" aria-pressed="false"><span>${r.title}</span><span aria-hidden="true">›</span></button>`).join('')}</div>
    </section>
    <section id="reportResult"><h2 id="reportTitle">Report results</h2>
      <div id="reportControls"></div><p id="reportMessage" class="muted" role="status"></p>
      <div class="reportData" id="reportData">
        <div id="reportChartWrap" hidden><div class="chartBox"><canvas id="reportChart"></canvas></div><p id="reportChartNote" class="muted" hidden></p></div>
        <div id="reportRows" hidden></div>
      </div>
    </section></div>`;
  const validation = liveValidation({
    // Checks that the report threshold fits a nonnegative 32-bit integer.
    n: v => /^\d+$/.test(v.trim()) && Number(v) <= 2147483647 ? '' : 'Enter a whole number from 0 to 2147483647',
    // Requires an account number within the report field's length limit.
    reportAccount: v => v.trim() && v.trim().length <= 20 ? '' : 'Enter an account number (up to 20 characters)'
  });
  let chart = null;
  let generation = 0;
  const palette = ['#176b87', '#16a085', '#e5a44a', '#c95362', '#7867ba', '#8495ad', '#4069a8', '#b17d46', '#508d91', '#8264a4'];

  // Disposes of the previous chart and clears its report rows.
  function clearResults() {
    if (chart) { chart.destroy(); chart = null; }
    $('#reportChartWrap').hidden = true;
    $('#reportRows').hidden = true;
    $('#reportRows').replaceChildren();
    $('#reportData').classList.remove('hasBoth');
  }

  // Draws a chart when the selected report has chart data.
  function drawReport(kind, rows) {
    if (!kind || !rows.length || typeof Chart === 'undefined') return false;
    let type = 'bar', labels, datasets, note = '';
    if (kind === 'daily' || kind === 'overviewDaily') {
      const dates = [...new Set(rows.map(r => r.day))].sort();
      labels = kind === 'daily' ? dates.slice(-30) : dates;
      const totals = new Map(rows.map(r => [r.day + '|' + r.type, Number(r.total_amount)]));
      const types = kind === 'daily' ? ['DEPOSIT', 'WITHDRAWAL', 'TRANSFER'] : ['DEPOSIT', 'WITHDRAWAL'];
      datasets = types.map((t, i) => ({ label: t, data: labels.map(day => totals.get(day + '|' + t) || 0), backgroundColor: ['#168575', '#d46b66', '#e5a44a'][i], borderRadius: 4 }));
      if (kind === 'daily' && dates.length > 30) note = 'Chart: latest 30 available dates. Table: complete report.';
    } else if (kind === 'types' || kind === 'outcomes') {
      type = 'doughnut';
      labels = rows.map(r => kind === 'types' ? r.type : r.status);
      datasets = [{ data: rows.map(r => Number(r.transactions)), backgroundColor: palette }];
    } else {
      const visible = rows.slice(0, 10);
      type = kind === 'failures' ? 'doughnut' : 'bar';
      labels = visible.map(r => kind === 'failures' ? `${r.error_category}: ${r.reason}` : r.account_number);
      datasets = [{ label: kind === 'failures' ? 'Occurrences' : 'Transactions', data: visible.map(r => Number(kind === 'failures' ? r.occurrences : r.transactions)), backgroundColor: kind === 'failures' ? palette : palette[0], borderRadius: 4 }];
      if (rows.length > 10) note = 'Chart: first 10 results. Table: complete report.';
    }
    $('#reportChartWrap').hidden = false;
    $('#reportChartNote').textContent = note;
    $('#reportChartNote').hidden = !note;
    chart = new Chart($('#reportChart'), { type, data: { labels, datasets }, options: { responsive: true, maintainAspectRatio: false, plugins: { legend: { display: type === 'doughnut' || kind === 'daily' || kind === 'overviewDaily', position: 'bottom' } }, ...(type === 'bar' ? { scales: { y: { beginAtZero: true } } } : {}) } });
    return true;
  }

  // Loads the selected report and ignores responses from earlier selections.
  async function run(report, url, page = 0) {
    const request = ++generation;
    clearResults();
    $('#reportMessage').textContent = 'Running report…';
    let rows, result;
    if (report.data !== undefined) {
      rows = report.data;
    } else {
      const res = await api(report.paged ? `${url}?page=${page}&size=20` : url);
      if (request !== generation) return;
      if (!res.ok) {
        $('#reportMessage').textContent = 'Unable to load report.';
        $('#reportRows').hidden = false;
        $('#reportRows').innerHTML = `<p class="FAILED">${esc(problem(res))}</p>`;
        return;
      }
      result = res.data;
      rows = report.paged ? result.rows : result;
    }
    const hasChart = drawReport(report.kind, rows);
    const showTable = !report.chartOnly || !hasChart;
    $('#reportMessage').textContent = report.description || `${report.paged ? result.total : rows.length} records`;
    $('#reportRows').hidden = !showTable;
    if (showTable) $('#reportRows').innerHTML = table(rows) + (report.paged ? pagerHtml(result) : '');
    if (report.paged) onPage($('#reportRows'), p => run(report, url, p));
    $('#reportData').classList.toggle('hasBoth', hasChart && showTable);
  }

  // Opens the report or prompts for the filter it needs.
  function selectReport(index) {
    const report = reports[index];
    ++generation;
    clearResults();
    $('#reportPanel').querySelectorAll('[data-report]').forEach(button => {
      button.setAttribute('aria-pressed', String(Number(button.dataset.report) === index));
    });
    $('#reportTitle').textContent = report.title;
    $('#reportControls').innerHTML = report.input ? `<div class="reportControls">${report.input}<button type="button" id="runSelectedReport">Run Report</button></div>` : '';
    if (!report.field) {
      run(report, base + (report.path || ''));
      return;
    }
    $('#reportMessage').textContent = 'Enter a value to run this report.';
    // Validates the filter before running the selected report.
    const submit = () => {
      if (!validation.check([report.field])) return;
      const value = encodeURIComponent($('#' + report.field).value.trim());
      run(report, base + report.path + (report.field === 'n' ? '?min=' : '') + value);
    };
    $('#runSelectedReport').addEventListener('click', submit);
    $('#' + report.field).addEventListener('keydown', e => { if (e.key === 'Enter') submit(); });
  }
  $('#reportPanel').querySelectorAll('[data-report]').forEach(button => button.addEventListener('click', () => selectReport(Number(button.dataset.report))));
  selectReport(0);
}


// ---------- transactions ----------
// Displays the transaction form and handles submissions and retries.
async function renderTransactions() {
  const customer = me.role === 'CUSTOMER';
  let accounts = [];
  if (customer) {
    const res = await api('/api/accounts?size=100');
    if (res.ok) accounts = res.data.rows;
  }
  // Shows an account picker when eligible accounts are available, or a text field otherwise.
  const accountField = (id, ownOnly) => (ownOnly && accounts.length > 0)
    ? `<select id="${id}"><option value="">Choose one of your accounts</option>${accounts.map((a) =>
        `<option value="${esc(a.account_number)}">${esc(a.account_number)} (balance ${esc(a.balance)})</option>`).join('')}</select>`
    : `<input id="${id}" placeholder="ACC1000001">`;

  content().innerHTML = ` ${pageIntro('New transaction', 'Choose the operation and enter the account details.')}<section class="narrow transactionPanel"><h2>Transaction details</h2>
    <label for="type">Transaction type</label>
    <div class="typeChoices" role="group" aria-label="Transaction type"><button type="button" data-type="DEPOSIT" aria-pressed="true">↓ Deposit</button><button type="button" data-type="WITHDRAWAL" aria-pressed="false">↑ Withdraw</button><button type="button" data-type="TRANSFER" aria-pressed="false">↔ Transfer</button></div><select id="type" class="srOnly" tabindex="-1" aria-hidden="true"><option>DEPOSIT</option><option>WITHDRAWAL</option><option>TRANSFER</option></select>
    <div id="sourceBox"><label for="source">Source account</label>${accountField('source', customer)}</div>
    <div id="destinationBox"><label for="destination">Destination account</label><span id="destinationField"></span></div>
    <label for="amount">Amount (INR)</label><div class="amountField"><span>₹</span><input id="amount" inputmode="decimal" placeholder="500.00"></div>
    <label>Channel</label>
    <select id="channel"><option>INTERNET</option><option>MOBILE</option><option>ATM</option><option>BRANCH</option><option>UPI</option></select>
    <div><button id="submit">Submit transaction</button><button class="secondary" id="resend" disabled>Resend last request</button></div>
    <p id="result" class="transactionResult" role="status" aria-live="polite"></p><p id="requestId" class="muted"></p></section>`;

  const type = $('#type');
  const validation = liveValidation({
    // Requires a source account for withdrawals and transfers.
    source: value => type.value === 'DEPOSIT' ? '' : accountError(value),
    // Checks the destination when required and rejects transfers to the same account.
    destination: value => {
      if (type.value === 'WITHDRAWAL') return '';
      return accountError(value) || (type.value === 'TRANSFER' && value.trim() === $('#source').value.trim()
        ? 'Source and destination must be different' : '');
    },
    amount: amountError
  }, {source: ['destination']});
  // Updates the account fields and their errors when the operation changes.
  const sync = () => {
    $('#sourceBox').style.display = type.value === 'DEPOSIT' ? 'none' : '';
    $('#destinationBox').style.display = type.value === 'WITHDRAWAL' ? 'none' : '';
    $('#destinationField').innerHTML = accountField('destination', customer && type.value === 'DEPOSIT');
    validation.clear(['source', 'destination']);
  };
  type.addEventListener('change', sync);
  document.querySelectorAll('[data-type]').forEach((button) => button.addEventListener('click', () => {
    if (type.value === button.dataset.type) return;
    type.value = button.dataset.type;
    document.querySelectorAll('[data-type]').forEach((b) => b.setAttribute('aria-pressed', String(b === button)));
    sync();
  }));
  sync();

  let lastBody = null;
  let busy = false;
  let unresolved = false;

  // Sends the request and keeps its ID available for an unconfirmed outcome.
  async function send(body) {
    if (busy) return;
    busy = true;
    $('#submit').disabled = true;
    $('#resend').disabled = true;
    $('#result').textContent = 'Sending transaction…';
    $('#requestId').textContent = 'Request ID: ' + body.transactionId;
    try {
      const res = await api('/api/transactions', { method: 'POST', body, quiet: true });
      const r = res.data;
      const knownOutcome = r && ['SUCCESS', 'DUPLICATE', 'REJECTED', 'FAILED'].includes(r.status);
      unresolved = !knownOutcome;
      if (knownOutcome) {
        $('#result').innerHTML = `Result: <b class="${esc(r.status)}">${esc(r.status)}</b> ${esc(r.reason)}`;
        if (r.status === 'DUPLICATE') {
          $('#result').textContent += ' — check history for the original outcome.';
        }
        $('#amount').value = '';
        validation.clear(['amount']);
      } else {
        $('#result').textContent = 'Outcome unconfirmed. Retry using the same transaction ID. ' + problem(res);
      }
    } catch (e) {
      unresolved = true;
      $('#result').textContent = 'Outcome unconfirmed. Retry using the same transaction ID.';
    } finally {
      busy = false;
      $('#submit').disabled = unresolved;
      $('#resend').disabled = false;
    }
  }

  $('#submit').addEventListener('click', () => {
    if (busy || unresolved) return;
    const t = type.value;
    const amount = $('#amount').value.trim();
    if (!validation.check()) return;
    lastBody = {
      transactionId: newId(),
      type: t,
      channel: $('#channel').value,
      sourceAccount: t === 'DEPOSIT' ? null : ($('#source').value.trim() || null),
      destinationAccount: t === 'WITHDRAWAL' ? null : ($('#destination').value.trim() || null),
      amount: amount
    };
    send(lastBody);
  });
  $('#resend').addEventListener('click', () => { if (lastBody) send(lastBody); });
}

// ---------- history (paginated) ----------
// Displays paged history for a customer or a single account.
function renderHistory() {
  const staff = me.role !== 'CUSTOMER';
  content().innerHTML = `<section><h2>Transaction history</h2>${staff
    ? `<label for="customerId">Customer id</label><input id="customerId" value="2"> <button id="byCustomer">Show customer history</button>
       <label for="accountNumber">Account number</label><input id="accountNumber" value="ACC1000002"> <button id="byAccount">Show account history</button>`
    : `<label for="accountNumber">Account number (optional)</label><input id="accountNumber" placeholder="leave empty for all my accounts">
       <button id="byAccount">Filter by account</button> <button id="all">All my accounts</button>`}
    <div id="result"></div></section>`;
  const validation = liveValidation({
    ...(staff ? {customerId: positiveId} : {}),
    // Lets customers leave the account filter empty to see all their accounts.
    accountNumber: value => !staff && !value.trim() ? '' : accountError(value)
  });
  // Builds the history URL for a customer ID.
  const customerUrl = (id) => '/api/reports/customer-history/' + encodeURIComponent(id);
  // Builds the history URL for an account number.
  const accountUrl = (n) => '/api/reports/account-history/' + encodeURIComponent(n);
  // Loads one history page and connects its paging buttons.
  const show = async (url, page) => {
    $('#result').innerHTML = loading;
    const res = await api(`${url}?page=${page}&size=20`);
    if (!res.ok) { $('#result').innerHTML = `<p class="FAILED">${esc(problem(res))}</p>`; return; }
    $('#result').innerHTML = table(res.data.rows) + pagerHtml(res.data);
    onPage($('#result'), (p) => show(url, p));
  };
  if (staff) {
    $('#byCustomer').addEventListener('click', () => {
      if (validation.check(['customerId'])) show(customerUrl($('#customerId').value.trim()), 0);
    });
    $('#byAccount').addEventListener('click', () => {
      if (validation.check(['accountNumber'])) show(accountUrl($('#accountNumber').value.trim()), 0);
    });
  } else {
    $('#byAccount').addEventListener('click', () => {
      if (!validation.check(['accountNumber'])) return;
      const n = $('#accountNumber').value.trim();
      show(n ? accountUrl(n) : customerUrl(me.customerId), 0);
    });
    $('#all').addEventListener('click', () => show(customerUrl(me.customerId), 0));
    show(customerUrl(me.customerId), 0);
  }
}

// ---------- accounts (list, search, freeze / unfreeze / close) ----------
// Displays searchable accounts and the status actions available to managers.
function renderAccounts() {
  const manager = me.role === 'BRANCH_MANAGER';
  content().innerHTML = `<section><h2>Accounts</h2>
    <input id="q" aria-label="Search account number" placeholder="Account number starts with..."> <button id="search">Search</button>
    <p id="message" class="muted"></p><div id="result"></div></section>`;
  // Chooses account actions based on the current status.
  const actionButtons = (r) => {
    // Builds an action button for this account number.
    const button = (action, label) => `<button data-action="${action}" data-account="${esc(r.account_number)}">${label}</button>`;
    if (r.status === 'ACTIVE') return button('FREEZE', 'Freeze') + button('CLOSE', 'Close');
    if (r.status === 'FROZEN') return button('UNFREEZE', 'Unfreeze') + button('CLOSE', 'Close');
    return '';
  };
  // Fetches a page of matching accounts and connects its status buttons.
  const load = async (page) => {
    $('#result').innerHTML = loading;
    const res = await api(`/api/accounts?page=${page}&size=20&q=${encodeURIComponent($('#q').value.trim())}`);
    if (!res.ok) { $('#result').innerHTML = `<p class="FAILED">${esc(problem(res))}</p>`; return; }
    const columns = ['account_number', 'customer', 'branch', 'balance', 'status'];
    if (me.role !== 'CUSTOMER') {
      columns.unshift('customer_id');
    }
    const head = columns.map((c) => `<th>${esc(c.replace(/_/g, ' '))}</th>`).join('') + (manager ? '<th>actions</th>' : '');
    const rows = res.data.rows.map((r) => '<tr>' + columns.map((c) => `<td>${cell(c, r[c])}</td>`).join('')
      + (manager ? `<td>${actionButtons(r)}</td>` : '') + '</tr>').join('');
    $('#result').innerHTML = `<div class="tableWrap"><table><thead><tr>${head}</tr></thead><tbody>${rows}</tbody></table></div>` + pagerHtml(res.data);
    onPage($('#result'), load);
    $('#result').querySelectorAll('[data-action]').forEach((b) => b.addEventListener('click', async () => {
      if (b.dataset.action === 'CLOSE' && !confirm('Close this account? This cannot be undone.')) return;
      const out = await api(`/api/accounts/${encodeURIComponent(b.dataset.account)}/status`, {
        method: 'POST', body: { action: b.dataset.action }
      });
      $('#message').textContent = out.ok ? `${b.dataset.account} is now ${out.data.status}` : problem(out);
      load(page);
    }));
  };
  $('#search').addEventListener('click', () => load(0));
  $('#q').addEventListener('keydown', (e) => { if (e.key === 'Enter') load(0); });
  load(0);
}

// ---------- staff screens ----------
// Lets a manager register a walk-in customer or open an additional account.
function renderWalkIn() {
  const fields = [['firstName', 'First name'], ['lastName', 'Last name'], ['email', 'Email (also the login name)'],
    ['phone', 'Phone (10 to 15 digits)'], ['address', 'Address'], ['dateOfBirth', 'Date of birth', 'date']];
  content().innerHTML = `<section class="narrow"><h2>Open an account (walk-in customer)</h2>
    ${fields.map(([id, label, type]) => `<label for="${id}">${label}</label><input id="${id}" type="${type || 'text'}">`).join('')}
    <div><button id="open">Open account</button></div><p id="message" class="FAILED"></p><div id="result"></div></section>
    <section class="narrow">
      <h2>Open additional account</h2>
      <label for="existingCustomer">Existing customer ID</label>
      <input id="existingCustomer" type="number" min="1">
      <button id="openAdditional">Open account</button>
      <p id="additionalResult"></p>
    </section>`;
  const validation = liveValidation({
    firstName: requiredText('First name', 50),
    lastName: requiredText('Last name', 50),
    // Checks the length and format of the email used for the customer's login.
    email: value => value.trim().length <= 100 && /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(value.trim()) ? '' : 'Enter a valid email (up to 100 characters)',
    // Requires a phone number containing 10 to 15 digits.
    phone: value => /^\d{10,15}$/.test(value.trim()) ? '' : 'Enter 10 to 15 digits',
    address: requiredText('Address', 255),
    dateOfBirth: birthDateError
  });
  const additionalValidation = liveValidation({existingCustomer: positiveId});
  $('#open').addEventListener('click', async () => {
    if (!validation.check()) return;
    const button = $('#open');
    button.disabled = true;
    const body = Object.fromEntries(fields.map(([id]) => [id, $('#' + id).value]));
    body.dateOfBirth = body.dateOfBirth || null;
    const res = await api('/api/walk-in', { method: 'POST', body });
    button.disabled = false;
    if (!res.ok) { $('#message').textContent = problem(res); return; }
    $('#message').textContent = '';
    fields.forEach(([id]) => { $('#' + id).value = ''; });
    validation.clear();
    $('#result').innerHTML = credentials([['Customer ID', res.data.customerId],['Account number', res.data.accountNumber], ['Login name', res.data.username],
      ['Temporary password', res.data.temporaryPassword]]);
  });
  $('#openAdditional').addEventListener('click', async () => {
    const button = $('#openAdditional');
    const id = Number($('#existingCustomer').value);
    if (!additionalValidation.check()) return;
    button.disabled = true;
    try {
      const res = await api(`/api/walk-in/${id}`, { method: 'POST' });
      $('#additionalResult').textContent = res.ok ? 'Account opened: ' + res.data.accountNumber : problem(res);
      if (res.ok) { $('#existingCustomer').value = ''; additionalValidation.clear(); }
    } finally {
      button.disabled = false;
    }
  });
}

// Lists branches and lets an administrator register a new one.
async function renderBranches() {
  const ids = ['name', 'ifscCode', 'address', 'city', 'state', 'postalCode'];
  content().innerHTML = `<section><h2>Branches</h2><div id="list">Loading...</div></section>
    <section class="narrow"><h3>Create a branch</h3>
      <label for="name">Name</label><input id="name">
      <label for="ifscCode">IFSC code (4 letters, a zero, 6 letters or digits)</label><input id="ifscCode">
      <label for="address">Address</label><input id="address">
      <label for="city">City</label><input id="city">
      <label for="state">State</label><input id="state">
      <label for="postalCode">Postal code</label><input id="postalCode">
      <div><button id="create">Create branch</button></div><p id="message"></p></section>`;
  const validation = liveValidation({
    name: requiredText('Branch name', 255),
    // Checks the branch code after trimming it and converting it to uppercase.
    ifscCode: value => /^[A-Z]{4}0[A-Z0-9]{6}$/.test(value.trim().toUpperCase()) ? '' : 'Use 4 letters, a zero and 6 letters or digits',
    address: requiredText('Address', 255),
    city: requiredText('City', 100),
    state: requiredText('State', 100),
    postalCode: requiredText('Postal code', 20)
  });
  // Refreshes the branch list from the server.
  const load = async () => {
    const res = await api('/api/admin/branches');
    $('#list').innerHTML = res.ok ? table(res.data) : `<p class="FAILED">${esc(problem(res))}</p>`;
  };
  $('#create').addEventListener('click', async () => {
    if (!validation.check()) return;
    const res = await api('/api/admin/branches', {
      method: 'POST', body: Object.fromEntries(ids.map((id) => [id, $('#' + id).value]))
    });
    $('#message').className = res.ok ? 'SUCCESS' : 'FAILED';
    $('#message').textContent = res.ok ? `Branch created (id ${res.data.branchId})` : problem(res);
    if (res.ok) { ids.forEach((id) => { $('#' + id).value = ''; }); validation.clear(); load(); }
  });
  load();
}

// Lets an administrator create a manager login for a selected branch.
async function renderStaff() {
  const branches = await api('/api/admin/branches');
  const options = (branches.ok ? branches.data : []).map((b) =>
    `<option value="${esc(b.branch_id)}">${esc(b.name)} (${esc(b.city)})</option>`).join('');
  content().innerHTML = `<section class="narrow"><h2>Create a branch manager</h2>
    <label for="username">Username</label><input id="username">
    <label for="branch">Branch</label><select id="branch"><option value="">Choose a branch</option>${options}</select>
    <div><button id="create">Create manager</button></div><p id="message" class="FAILED"></p><div id="result"></div></section>`;
  const validation = liveValidation({
    // Checks the length and allowed characters of a manager username.
    username: value => /^[A-Za-z0-9._-]{3,50}$/.test(value.trim()) ? '' : 'Use 3 to 50 letters, digits, dots, dashes or underscores',
    // Requires a branch with a positive ID.
    branch: value => value ? positiveId(value) : 'Choose a branch'
  });
  $('#create').addEventListener('click', async () => {
    if (!validation.check()) return;
    const res = await api('/api/admin/managers', {
      method: 'POST', body: { username: $('#username').value, branchId: Number($('#branch').value) }
    });
    if (!res.ok) { $('#message').textContent = problem(res); return; }
    $('#message').textContent = '';
    $('#username').value = '';
    validation.clear();
    $('#result').innerHTML = credentials([['Login name', res.data.username], ['Temporary password', res.data.temporaryPassword]]);
  });
}

// ---------- routing ----------
const pages = {
  '/': { render: renderHome, public: true },
  '/login': { render: renderLogin, public: true },
  '/change-password': { render: renderChangePassword },
  '/dashboard': { render: renderCustomerDashboard, roles: ['CUSTOMER'] },
  '/admin': { render: renderStaffDashboard, roles: ['ADMIN'] },
  '/manager': { render: renderStaffDashboard, roles: ['BRANCH_MANAGER'] },
  '/transactions': {render: renderTransactions,  roles: ['BRANCH_MANAGER', 'CUSTOMER']},
  '/history': { render: renderHistory },
  '/accounts': { render: renderAccounts },
  '/profile': { render: renderProfile },
  '/walk-in': { render: renderWalkIn, roles: ['BRANCH_MANAGER'] },
  '/branches': { render: renderBranches, roles: ['ADMIN'] },
  '/staff': { render: renderStaff, roles: ['ADMIN'] }
};

// Checks the session and role before opening the requested page.
async function start(historyNavigation = performance.getEntriesByType('navigation')[0]?.type === 'back_forward') {
  await fetch('/api/auth/csrf');   // makes the server write the XSRF-TOKEN cookie
  const res = await api('/api/auth/me', { quiet: true });
  me = res.ok ? res.data : null;

  if (historyNavigation &&
      ['/', '/login'].includes(window.location.pathname)) {
    if (me) {
      const logout = await api('/api/auth/logout', {
        method: 'POST',
        quiet: true
      });

      if (!logout.ok && logout.status !== 401) {
        throw new Error('Unable to end session. Reload and try again.');
      }

      redirect('/login');
      return;
    }

    if (res.status !== 401) {
      throw new Error('Unable to verify session.');
    }
  }
  const path = location.pathname;
  const page = pages[path];
  if (!page) { layout(); content().innerHTML = '<section><p>Page not found.</p></section>'; return; }
  if (!page.public && !me) {redirect('/login');return;  }
  if (me && me.mustChangePassword && path !== '/change-password') {redirect('/change-password');return;}
  if (path === '/login' && me) {redirect('/');return;}
  layout();
  if (page.roles && !page.roles.includes(me.role)) {
    content().innerHTML = `
        <section class="narrow">
            <h2>Access denied</h2>
            <p>You are currently logged in as ${esc(roleName(me.role))}.</p>
            <p>Log out to access this page with an authorized account.</p>
            <button id="switchAccount">Log out</button>
            <a class="button secondary" href="${homeFor(me.role)}">
                Back to dashboard
            </a>
        </section>`;

    $('#switchAccount').addEventListener('click', () => {
      $('#logout').click();
    });

    return;
  }
  await page.render();
}
window.addEventListener('pageshow', (event) => {
  if (event.persisted) {
    $('#app').replaceChildren();
    start(true).catch(showWorkspaceError);
  }
});
// Shows a reload link when the workspace cannot open.
function showWorkspaceError(error) {
  console.error('Workspace error:', error);

  $('#app').innerHTML = `
        <main>
            <section>
                <h2>Unable to load workspace</h2>
                <p>${esc(error.message)}</p>
                <a class="button" href="/">Reload</a>
            </section>
        </main>`;
}
start().catch(showWorkspaceError);