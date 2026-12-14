import { t, locale } from './i18n.js';

// DOM helper. Text is always inserted as text nodes, never parsed as HTML (XSS prevention).
export function h(tag, props = {}, ...children) {
  const el = document.createElement(tag);
  for (const [key, value] of Object.entries(props || {})) {
    if (value === null || value === undefined || value === false) continue;
    if (key.startsWith('on')) el.addEventListener(key.slice(2), value);
    else if (key === 'class') el.className = value;
    else if (key in el && key !== 'list') el[key] = value;
    else el.setAttribute(key, value);
  }
  el.append(...children.flat(Infinity).filter(c => c !== null && c !== undefined && c !== false));
  return el;
}

export const session = {
  get user() { return JSON.parse(sessionStorage.getItem('gg.user') || 'null'); },
  get token() { return sessionStorage.getItem('gg.token'); },
  start(token, user) {
    sessionStorage.setItem('gg.token', token);
    sessionStorage.setItem('gg.user', JSON.stringify(user));
  },
  update(user) { sessionStorage.setItem('gg.user', JSON.stringify(user)); },
  // Clearing everything also removes cached job data and addresses (privacy, NFR-03).
  clear() { sessionStorage.clear(); }
};

export class ApiError extends Error {
  constructor(status, code, message) {
    super(message);
    this.status = status;
    this.code = code;
  }
  get retryable() { return this.status === 0 || this.status >= 500; }
}

export async function api(path, { method = 'GET', body } = {}) {
  const headers = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (session.token) headers.Authorization = 'Bearer ' + session.token;
  let response;
  try {
    response = await fetch('/api' + path, {
      method, headers, body: body === undefined ? undefined : JSON.stringify(body)
    });
  } catch {
    throw new ApiError(0, 'OFFLINE', t('Connection problem. Reconnect and try again; nothing is duplicated.'));
  }
  const text = await response.text();
  const data = text ? JSON.parse(text) : null;
  if (!response.ok) {
    if (response.status === 401 && session.token) {
      session.clear();
      location.hash = '#/login';
    }
    throw new ApiError(response.status, data?.code, data?.message || response.statusText);
  }
  return data;
}

export function uuid() {
  if (crypto.randomUUID) return crypto.randomUUID();
  return 'id-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 12);
}

// One event ID per action until the server acknowledges it, so retries never duplicate.
export async function idempotent(key, send) {
  const storeKey = 'gg.event.' + key;
  const eventId = sessionStorage.getItem(storeKey) || uuid();
  sessionStorage.setItem(storeKey, eventId);
  try {
    const result = await send(eventId);
    sessionStorage.removeItem(storeKey);
    return result;
  } catch (error) {
    if (!error.retryable) sessionStorage.removeItem(storeKey);
    throw error;
  }
}

export function toast(message, isError = false) {
  const el = h('div', { class: 'toast' + (isError ? ' error' : '') }, message);
  document.getElementById('toasts').append(el);
  setTimeout(() => el.remove(), isError ? 7000 : 4000);
}

/** Runs an action from a button: disables it, reports errors, then reloads the view. */
export async function run(button, action, after) {
  if (button) button.disabled = true;
  try {
    const result = await action();
    if (result?.statusLabel) {
      toast((result.duplicate ? t('Already saved earlier') : t('Server confirmed')) + ': '
        + result.reference + ' · ' + t(result.statusLabel));
    }
    if (after) await after(result);
  } catch (error) {
    toast(error.message, true);
  } finally {
    if (button) button.disabled = false;
  }
}

export const button = (label, onclick, cls = '') =>
  h('button', { type: 'button', class: 'btn ' + cls, onclick: e => onclick(e.currentTarget) }, label);

export const field = (label, input) => h('label', {}, label, input);

export const facts = (rows) => h('dl', { class: 'facts' },
  rows.filter(Boolean).map(([k, v]) => [h('dt', {}, k), h('dd', {}, v)]));

export const badge = (status, label) => h('span', { class: 'badge ' + status }, t(label));

export const money = (value) => Number(value).toFixed(2) + ' SAR';

export const dateTime = (value) => new Date(value).toLocaleString(locale(),
  { weekday: 'short', day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });

export const slotText = (start, end) => dateTime(start) + ' – '
  + new Date(end).toLocaleTimeString(locale(), { hour: '2-digit', minute: '2-digit' });

export const formData = (form) => Object.fromEntries(new FormData(form).entries());

/** Bag tag entry: manual typing or USB scanner (Enter), with camera scanning where supported. */
export function tagInput(onChange) {
  const tags = [];
  const list = h('div', { class: 'row' });
  const input = h('input', { placeholder: t('Scan or type a bag tag'), maxLength: 20, autocapitalize: 'characters',
    'aria-label': t('Scan or type a bag tag'),
    onkeydown: e => { if (e.key === 'Enter') { e.preventDefault(); add(); } } });
  const video = h('video', { hidden: true, playsInline: true, muted: true });
  let stream = null;
  let bad = [];

  function draw() {
    list.replaceChildren(...tags.map(tag => h('span', { class: 'tag ' + (bad.includes(tag) ? 'bad' : 'ok') }, tag,
      h('button', { type: 'button', 'aria-label': 'remove ' + tag,
        onclick: () => { tags.splice(tags.indexOf(tag), 1); changed(); } }, '×'))));
  }
  function changed() { bad = []; draw(); onChange?.(tags, unexpected => { bad = unexpected; draw(); }); }
  function add(value = input.value) {
    const tag = value.trim().toUpperCase();
    if (tag && !tags.includes(tag)) { tags.push(tag); changed(); }
    input.value = '';
  }
  function stop() {
    stream?.getTracks().forEach(track => track.stop());
    stream = null;
    video.hidden = true;
  }
  async function scan(btn) {
    if (stream) { stop(); btn.textContent = t('Scan with camera'); return; }
    try {
      if (!('BarcodeDetector' in window)) throw new Error('unsupported');
      stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
      video.srcObject = stream;
      video.hidden = false;
      await video.play();
      btn.textContent = t('Stop camera');
      const detector = new window.BarcodeDetector();
      while (stream && video.isConnected) {
        (await detector.detect(video)).forEach(code => add(code.rawValue));
        await new Promise(resolve => setTimeout(resolve, 400));
      }
      stop();
    } catch {
      stop();
      toast(t('Camera scanning is not available here. Type the tag ID.'), true);
    }
  }
  const node = h('div', { class: 'form' },
    h('div', { class: 'row' }, h('div', { class: 'stack' }, input), button(t('Add'), () => add(), 'ghost'),
      button(t('Scan with camera'), scan, 'ghost')),
    video, list);
  return { node, tags: () => [...tags] };
}
