'use strict';

// ---------- helpers ----------
const $ = (selector) => document.querySelector(selector);
const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) =>
  ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const go = (path) => { window.location.href = path; };
const homeFor = (role) => (role === 'ADMIN' ? '/admin' : role === 'BRANCH_MANAGER' ? '/manager' : '/dashboard');
const newId = () => 'TXN-' + Date.now().toString(36) + Math.random().toString(36).slice(2, 6).toUpperCase();
const problem = (res) => (res.data && (res.data.message || res.data.error)) || (res.status === 0 ? 'Server not reachable' : 'HTTP ' + res.status);
const money = (v) => Number(v).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const content = () => $('#content');
let me = null;

function readCookie(name) {
  const found = document.cookie.split('; ').find((c) => c.startsWith(name + '='));
  return found ? decodeURIComponent(found.substring(name.length + 1)) : '';
}

// every server call goes through here: JSON in and out, the CSRF header on POSTs, shared 401 and 403 handling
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
      if (res.status === 401) go('/login');
      if (res.status === 403 && data && data.error === 'PASSWORD_CHANGE_REQUIRED') go('/change-password');
    }
    return { status: res.status, ok: res.ok, data };
  } catch (e) {
    return { status: 0, ok: false, data: null };
  }
}

const roleName = (role) => ({ADMIN: 'Administrator', BRANCH_MANAGER: 'Branch manager', CUSTOMER: 'Customer'}[role] || role);
const statusValues = new Set(['SUCCESS','FAILED','REJECTED','DUPLICATE','ACTIVE','INACTIVE','FROZEN','CLOSED']);
function cell(key, value) {
  if (key === 'status' && statusValues.has(value)) return `<span class="status ${value}">${esc(value)}</span>`;
  if (['amount', 'balance', 'total_amount'].includes(key) && value != null) return `<span class="amount">₹ ${esc(value)}</span>`;
  return esc(value);
}
const pageIntro = (title, subtitle) => `<div class="pageIntro"><div><p class="eyebrow">BANKING WORKSPACE</p><h1>${esc(title)}</h1><p>${esc(subtitle)}</p></div></div>`;
const loading = '<div class="loading" role="status"><span class="spinner"></span> Loading…</div>';

function table(rows) {
  if (!rows || rows.length === 0) return '<div class="empty"><strong>No records found</strong><p>There are no matching records to display.</p></div>';
  const columns = Object.keys(rows[0]);
  const head = columns.map((c) => `<th>${esc(c.replace(/_/g, ' '))}</th>`).join('');
  const body = rows.map((r) => '<tr>' + columns.map((c) => `<td>${cell(c, r[c])}</td>`).join('') + '</tr>').join('');
  return `<div class="tableWrap"><table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table></div>`;
}

function pagerHtml(p) {
  const pages = Math.max(1, Math.ceil(p.total / p.size));
  return `<div class="pager"><button data-page="${p.page - 1}" ${p.page <= 0 ? 'disabled' : ''}>Previous</button>
    <span>Page ${p.page + 1} of ${pages} (${p.total} rows)</span>
    <button data-page="${p.page + 1}" ${p.page + 1 >= pages ? 'disabled' : ''}>Next</button></div>`;
}

function onPage(container, handler) {
  container.querySelectorAll('[data-page]').forEach((b) =>
    b.addEventListener('click', () => handler(Number(b.dataset.page))));
}

const credentials = (lines) => `<div class="card">${lines.map(([k, v]) => `<div>${esc(k)}: <b>${esc(v)}</b></div>`).join('')}
  <p class="muted">Shown only once. The user must choose a new password at first sign-in.</p></div>`;

// ---------- layout ----------
function layout() {
  const links = [];
  if (me) {
    links.push([homeFor(me.role), 'Dashboard'], ['/transactions', 'Transactions'], ['/history', 'History'], ['/accounts', 'Accounts']);
    if (me.role === 'BRANCH_MANAGER') links.push(['/walk-in', 'Walk-in']);
    if (me.role === 'ADMIN') links.push(['/branches', 'Branches'], ['/staff', 'Staff']);
  }
  const path = location.pathname;
  const icons = {Dashboard:'▦',Transactions:'↔',History:'◷',Accounts:'▤','Walk-in':'+',Branches:'◇',Staff:'♙'};
  const nav = links.map(([href, text]) => `<a href="${href}" ${path === href ? 'class="active" aria-current="page"' : ''}><span class="navIcon" aria-hidden="true">${icons[text]}</span>${text}</a>`).join('');
  const who = me
    ? `<div class="who"><div class="avatar" aria-hidden="true">${esc(me.username.slice(0, 1).toUpperCase())}</div><div class="identity"><strong>${esc(me.username)}</strong><small>${esc(roleName(me.role))}</small></div><a href="/change-password">Password</a><button id="logout" class="secondary">Sign out</button></div>`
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
  if (logout) {
    logout.addEventListener('click', async () => {
      await api('/api/auth/logout', { method: 'POST', quiet: true });
      go('/login');
    });
  }
}

// ---------- public pages ----------
function renderHome() {
  content().innerHTML = `<section class="hero"><div><p class="eyebrow">BANKING TRANSACTION SYSTEM</p><h1>Banking made clear.</h1><p>Manage accounts, move money and review transactions with an auditable record of every outcome.</p><a class="button" href="${me ? homeFor(me.role) : '/login'}">${me ? 'Open dashboard' : 'Sign in to your workspace'} <span aria-hidden="true">→</span></a></div><div class="heroArt" aria-hidden="true"><div class="heroCard"><span>TRANSACTION SYSTEM</span><strong>₹</strong><div>Deposits · Withdrawals · Transfers</div></div></div></section><div class="featureGrid"><section><span class="featureIcon">↔</span><h3>Transactions</h3><p>Deposit, withdraw and transfer money.</p></section><section><span class="featureIcon">▤</span><h3>Account management</h3><p>View balances, account status and history.</p></section><section><span class="featureIcon">▦</span><h3>Reporting</h3><p>Review transaction activity with scoped dashboards.</p></section></div>`;
}

function renderLogin() {
  content().innerHTML = `<section class="narrow loginPanel"><p class="eyebrow">WELCOME BACK</p><h1>Sign in</h1><p class="muted">Enter your credentials to access your banking workspace.</p>
    <label for="username">Username</label><input id="username" autocomplete="username" required>
    <label for="password">Password</label><div class="passwordField"><input id="password" type="password" autocomplete="current-password" required><button id="togglePassword" type="button" class="secondary" aria-pressed="false">Show</button></div>
    <div><button id="signin">Sign in</button></div><p id="message" class="FAILED"></p></section>`;
  $('#togglePassword').addEventListener('click', () => {
    const visible = $('#password').type === 'password';
    $('#password').type = visible ? 'text' : 'password';
    $('#togglePassword').textContent = visible ? 'Hide' : 'Show';
    $('#togglePassword').setAttribute('aria-pressed', String(visible));
  });
  const submit = async () => {
    if ($('#signin').disabled) return;
    if (!$('#username').reportValidity() || !$('#password').reportValidity()) return;
    $('#signin').disabled = true;
    $('#signin').textContent = 'Signing in…';
    const res = await api('/api/auth/login', {
      method: 'POST', quiet: true, body: { username: $('#username').value, password: $('#password').value }
    });
    if (res.ok) go(res.data.mustChangePassword ? '/change-password' : homeFor(res.data.role));
    else { $('#message').textContent = res.status === 401 ? 'Wrong username or password' : problem(res); $('#signin').disabled = false; $('#signin').textContent = 'Sign in'; }
  };
  $('#signin').addEventListener('click', submit);
  $('#password').addEventListener('keydown', (e) => { if (e.key === 'Enter') submit(); });
}

function renderChangePassword() {
  content().innerHTML = `<section class="narrow"><h2>Change password</h2>
    <p class="muted">8 to 72 characters, with a letter and a digit.</p>
    <label for="current">Current password</label><input id="current" type="password">
    <label for="next">New password</label><input id="next" type="password">
    <label for="again">New password again</label><input id="again" type="password">
    <div><button id="save">Save password</button></div><p id="message" class="FAILED"></p></section>`;
  $('#save').addEventListener('click', async () => {
    if ($('#next').value !== $('#again').value) { $('#message').textContent = 'The two new passwords differ'; return; }
    const res = await api('/api/auth/password', {
      method: 'POST', body: { currentPassword: $('#current').value, newPassword: $('#next').value }
    });
    if (res.ok) go(homeFor(res.data.role)); else $('#message').textContent = problem(res);
  });
}

// ---------- dashboards ----------
async function renderCustomerDashboard() {
  content().innerHTML = `${pageIntro('My dashboard', 'Your accounts and recent activity in one place.')}<div class="quickActions"><a class="button" href="/transactions">New transaction →</a><a class="button secondary" href="/history">View history</a></div><section><h2>My accounts</h2><div id="accounts">${loading}</div></section><section><h2>Latest transactions</h2><div id="latest">${loading}</div></section>`;
  const [accounts, history] = await Promise.all([
    api('/api/accounts?size=50'),
    api('/api/reports/customer-history/' + me.customerId + '?size=10')
  ]);
  $('#accounts').innerHTML = accounts.ok ? table(accounts.data.rows) : `<p class="FAILED">${esc(problem(accounts))}</p>`;
  $('#latest').innerHTML = history.ok ? table(history.data.rows) : `<p class="FAILED">${esc(problem(history))}</p>`;
}

function drawCharts(d) {
  if (typeof Chart === 'undefined') {
    document.querySelectorAll('.chartBox').forEach((box) => { box.textContent = 'Charts could not load (Chart.js is not reachable).'; });
    return;
  }
  const palette = ['#176b87', '#16a085', '#e5a44a', '#c95362', '#7867ba', '#8495ad'];
  const options = { responsive: true, maintainAspectRatio: false, plugins: { legend: { position: 'bottom', labels: { usePointStyle: true, padding: 16 } } } };
  const days = [...new Set(d.daily.map((r) => r.day))].sort();
  const series = (type) => days.map((day) => {
    const row = d.daily.find((r) => r.day === day && r.type === type);
    return row ? Number(row.total_amount) : 0;
  });
  new Chart($('#dailyChart'), {
    type: 'bar',
    data: { labels: days, datasets: [
      { label: 'Deposits', data: series('DEPOSIT'), backgroundColor: '#168575', borderRadius: 4 },
      { label: 'Withdrawals', data: series('WITHDRAWAL'), backgroundColor: '#d46b66', borderRadius: 4 }] },
    options
  });
  new Chart($('#typeChart'), {
    type: 'doughnut',
    data: { labels: d.byType.map((r) => r.type), datasets: [{ data: d.byType.map((r) => Number(r.transactions)), backgroundColor: palette }] },
    options
  });
  new Chart($('#outcomeChart'), {
    type: 'doughnut',
    data: { labels: d.byOutcome.map((r) => r.status), datasets: [{ data: d.byOutcome.map((r) => Number(r.transactions)), backgroundColor: palette }] },
    options
  });
}

async function renderStaffDashboard() {
  const scope = me.role === 'ADMIN' ? 'bank-wide' : 'own branch';
  content().innerHTML = `<div class="dashboardHead">${pageIntro('Overview', `Reporting and transaction activity · ${scope}`)}<button class="secondary" id="refreshDashboard">↻ Refresh</button></div>
    <div class="tiles" id="tiles">${loading}</div>
    <div class="charts">
      <section class="wideChart"><h3>Daily deposits and withdrawals</h3><p class="muted">Last 15 days</p><div class="chartBox"><canvas id="dailyChart"></canvas></div></section>
      <section><h3>Transaction types</h3><div class="chartBox"><canvas id="typeChart"></canvas></div></section>
      <section><h3>Transaction outcomes</h3><div class="chartBox"><canvas id="outcomeChart"></canvas></div></section>
    </div>
    <section><h3>Top 10 accounts by volume</h3><div id="top">${loading}</div></section>
    <section><h3>Failed and rejected requests by reason</h3><div id="failures">${loading}</div></section>
    <section><h3>Daily transaction amount by type</h3><div id="dailyReport">${loading}</div></section>
    <section><h3>Accounts with more than N transactions</h3>
      <label for="n">N</label><input id="n" value="100"> <button id="showBusy">Show</button><div id="busy"></div></section>`;

  $('#refreshDashboard').addEventListener('click', () => location.reload());
  const loadBusy = async () => {
    $('#busy').innerHTML = loading;
    const res = await api('/api/reports/busy-accounts?min=' + encodeURIComponent($('#n').value));
    $('#busy').innerHTML = res.ok ? table(res.data) : `<p class="FAILED">${esc(problem(res))}</p>`;
  };
  $('#showBusy').addEventListener('click', loadBusy);

  const res = await api('/api/reports/dashboard');
  if (!res.ok) { $('#tiles').innerHTML = `<p class="FAILED">${esc(problem(res))}</p>`; return; }
  const d = res.data;
  $('#tiles').innerHTML = [
    ['Customers', Number(d.customers).toLocaleString('en-IN')],
    ['Accounts', Number(d.accounts).toLocaleString('en-IN')],
    ['Total balance', '₹ ' + money(d.totalBalance)],
    ['Transactions', Number(d.transactions).toLocaleString('en-IN')]
  ].map(([label, value]) => `<div class="tile"><div class="tileLabel">${label}</div><div class="tileValue">${esc(value)}</div><div class="tileAccent"></div></div>`).join('');
  $('#top').innerHTML = table(d.topAccounts);
  drawCharts(d);
  loadBusy();
  const failures = await api('/api/reports/failures-by-reason');
  $('#failures').innerHTML = failures.ok ? table(failures.data) : `<p class="FAILED">${esc(problem(failures))}</p>`;
  const daily = await api('/api/reports/daily-amount');
  $('#dailyReport').innerHTML = daily.ok ? table(daily.data) : `<p class="FAILED">${esc(problem(daily))}</p>`;
}

// ---------- transactions ----------
async function renderTransactions() {
  const customer = me.role === 'CUSTOMER';
  let accounts = [];
  if (customer) {
    const res = await api('/api/accounts?size=100');
    if (res.ok) accounts = res.data.rows;
  }
  // a customer picks from their own accounts; staff type the account number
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
  const sync = () => {
    $('#sourceBox').style.display = type.value === 'DEPOSIT' ? 'none' : '';
    $('#destinationBox').style.display = type.value === 'WITHDRAWAL' ? 'none' : '';
    $('#destinationField').innerHTML = accountField('destination', customer && type.value === 'DEPOSIT');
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
    if (!amount) {
      $('#result').textContent = 'Enter an amount';
      return;
    }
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
function renderHistory() {
  const staff = me.role !== 'CUSTOMER';
  content().innerHTML = `<section><h2>Transaction history</h2>${staff
    ? `<label for="customerId">Customer id</label><input id="customerId" value="2"> <button id="byCustomer">Show customer history</button>
       <label for="accountNumber">Account number</label><input id="accountNumber" value="ACC1000002"> <button id="byAccount">Show account history</button>`
    : `<label for="accountNumber">Account number (optional)</label><input id="accountNumber" placeholder="leave empty for all my accounts">
       <button id="byAccount">Filter by account</button> <button id="all">All my accounts</button>`}
    <div id="result"></div></section>`;
  const customerUrl = (id) => '/api/reports/customer-history/' + encodeURIComponent(id);
  const accountUrl = (n) => '/api/reports/account-history/' + encodeURIComponent(n);
  const show = async (url, page) => {
    $('#result').innerHTML = loading;
    const res = await api(`${url}?page=${page}&size=20`);
    if (!res.ok) { $('#result').innerHTML = `<p class="FAILED">${esc(problem(res))}</p>`; return; }
    $('#result').innerHTML = table(res.data.rows) + pagerHtml(res.data);
    onPage($('#result'), (p) => show(url, p));
  };
  if (staff) {
    $('#byCustomer').addEventListener('click', () => show(customerUrl($('#customerId').value.trim()), 0));
    $('#byAccount').addEventListener('click', () => show(accountUrl($('#accountNumber').value.trim()), 0));
  } else {
    $('#byAccount').addEventListener('click', () => {
      const n = $('#accountNumber').value.trim();
      show(n ? accountUrl(n) : customerUrl(me.customerId), 0);
    });
    $('#all').addEventListener('click', () => show(customerUrl(me.customerId), 0));
    show(customerUrl(me.customerId), 0);
  }
}

// ---------- accounts (list, search, freeze / unfreeze / close) ----------
function renderAccounts() {
  const manager = me.role === 'BRANCH_MANAGER';
  content().innerHTML = `<section><h2>Accounts</h2>
    <input id="q" aria-label="Search account number" placeholder="Account number starts with..."> <button id="search">Search</button>
    <p id="message" class="muted"></p><div id="result"></div></section>`;
  const actionButtons = (r) => {
    const button = (action, label) => `<button data-action="${action}" data-account="${esc(r.account_number)}">${label}</button>`;
    if (r.status === 'ACTIVE') return button('FREEZE', 'Freeze') + button('CLOSE', 'Close');
    if (r.status === 'FROZEN') return button('UNFREEZE', 'Unfreeze') + button('CLOSE', 'Close');
    return '';
  };
  const load = async (page) => {
    $('#result').innerHTML = loading;
    const res = await api(`/api/accounts?page=${page}&size=20&q=${encodeURIComponent($('#q').value.trim())}`);
    if (!res.ok) { $('#result').innerHTML = `<p class="FAILED">${esc(problem(res))}</p>`; return; }
    const columns = ['account_number', 'customer', 'branch', 'balance', 'status'];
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
  $('#open').addEventListener('click', async () => {
    const button = $('#open');
    button.disabled = true;
    const body = Object.fromEntries(fields.map(([id]) => [id, $('#' + id).value]));
    body.dateOfBirth = body.dateOfBirth || null;
    const res = await api('/api/walk-in', { method: 'POST', body });
    button.disabled = false;
    if (!res.ok) { $('#message').textContent = problem(res); return; }
    $('#message').textContent = '';
    fields.forEach(([id]) => { $('#' + id).value = ''; });
    $('#result').innerHTML = credentials([['Account number', res.data.accountNumber], ['Login name', res.data.username],
      ['Temporary password', res.data.temporaryPassword]]);
  });
  $('#openAdditional').addEventListener('click', async () => {
    const button = $('#openAdditional');
    const id = Number($('#existingCustomer').value);
    if (!Number.isSafeInteger(id) || id <= 0) {
      $('#additionalResult').textContent = 'Invalid customer ID';
      return;
    }
    button.disabled = true;
    try {
      const res = await api(`/api/walk-in/${id}`, { method: 'POST' });
      $('#additionalResult').textContent = res.ok ? 'Account opened: ' + res.data.accountNumber : problem(res);
      if (res.ok) $('#existingCustomer').value = '';
    } finally {
      button.disabled = false;
    }
  });
}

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
  const load = async () => {
    const res = await api('/api/admin/branches');
    $('#list').innerHTML = res.ok ? table(res.data) : `<p class="FAILED">${esc(problem(res))}</p>`;
  };
  $('#create').addEventListener('click', async () => {
    const res = await api('/api/admin/branches', {
      method: 'POST', body: Object.fromEntries(ids.map((id) => [id, $('#' + id).value]))
    });
    $('#message').className = res.ok ? 'SUCCESS' : 'FAILED';
    $('#message').textContent = res.ok ? `Branch created (id ${res.data.branchId})` : problem(res);
    if (res.ok) { ids.forEach((id) => { $('#' + id).value = ''; }); load(); }
  });
  load();
}

async function renderStaff() {
  const branches = await api('/api/admin/branches');
  const options = (branches.ok ? branches.data : []).map((b) =>
    `<option value="${esc(b.branch_id)}">${esc(b.name)} (${esc(b.city)})</option>`).join('');
  content().innerHTML = `<section class="narrow"><h2>Create a branch manager</h2>
    <label for="username">Username</label><input id="username">
    <label for="branch">Branch</label><select id="branch"><option value="">Choose a branch</option>${options}</select>
    <div><button id="create">Create manager</button></div><p id="message" class="FAILED"></p><div id="result"></div></section>`;
  $('#create').addEventListener('click', async () => {
    const res = await api('/api/admin/managers', {
      method: 'POST', body: { username: $('#username').value, branchId: Number($('#branch').value) }
    });
    if (!res.ok) { $('#message').textContent = problem(res); return; }
    $('#message').textContent = '';
    $('#username').value = '';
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
  '/transactions': { render: renderTransactions },
  '/history': { render: renderHistory },
  '/accounts': { render: renderAccounts },
  '/walk-in': { render: renderWalkIn, roles: ['BRANCH_MANAGER'] },
  '/branches': { render: renderBranches, roles: ['ADMIN'] },
  '/staff': { render: renderStaff, roles: ['ADMIN'] }
};

async function start() {
  await fetch('/api/auth/csrf');   // makes the server write the XSRF-TOKEN cookie
  const res = await api('/api/auth/me', { quiet: true });
  me = res.ok ? res.data : null;

  const path = location.pathname;
  const page = pages[path];
  if (!page) { layout(); content().innerHTML = '<section><p>Page not found.</p></section>'; return; }
  if (!page.public && !me) { go('/login'); return; }
  if (me && me.mustChangePassword && path !== '/change-password') { go('/change-password'); return; }
  if (path === '/login' && me) { go(homeFor(me.role)); return; }
  layout();
  if (page.roles && !page.roles.includes(me.role)) {
    content().innerHTML = '<section><p>You are not allowed to open this page.</p></section>';
    return;
  }
  await page.render();
}

start().catch(() => { $('#app').innerHTML = '<main><section><h2>Unable to load workspace</h2><p>Check the server connection and try again.</p><a class="button" href="/">Reload</a></section></main>'; });
