import { t } from './i18n.js';
import { h, api, session, button, field, facts, badge, money, dateTime, slotText, formData, run, toast, uuid }
  from './core.js';

const typeLabel = (type) => t(type === 'IN_HOUSE' ? 'Ghasla Go facility' : 'Partner laundry');

// Kept in memory only: the position is never saved in the browser or on the server.
let origin = null;

const REASONS = { NEAREST: 'Closest to you', CHEAPEST: 'Lowest price', FASTEST: 'Fastest turnaround',
  EARLIEST: 'Earliest pickup' };

const mapLink = (p) => `https://www.google.com/maps/search/?api=1&query=${p.latitude},${p.longitude}`;

function providerCard(p, rank, role) {
  return h('article', { class: 'card' + (p.type === 'IN_HOUSE' ? ' in-house' : '') + (rank?.recommended ? ' best' : '') },
    rank?.recommended ? h('div', { class: 'ribbon' }, '★ ' + t('Recommended for you')) : null,
    h('span', { class: 'badge' + (p.type === 'IN_HOUSE' ? ' olive' : '') }, typeLabel(p.type)),
    h('h3', {}, p.name),
    h('p', { class: 'muted', dir: 'auto' }, t(p.description || '')),
    rank ? h('div', { class: 'row' },
      h('span', { class: 'badge ' + (rank.near ? 'olive' : '') }, `${rank.distanceKm} ${t('km')} · ${t(rank.near ? 'Near you' : 'Far from you')}`),
      rank.reasons.map(r => h('span', { class: 'chip' }, t(REASONS[r])))) : null,
    h('div', {}, h('span', { class: 'price' }, money(p.pricePerBag)), ' ', h('span', { class: 'muted' }, t('per bag'))),
    facts([
      [t('Location'), h('span', {}, h('bdi', {}, p.location), h('br'),
        h('a', { href: mapLink(p), target: '_blank', rel: 'noopener noreferrer' }, t('Open in maps')))],
      [t('Service'), t(p.service)],
      [t('Bag limit'), String(p.bagLimit)],
      [t('Turnaround'), `${p.turnaroundHours} ${t('hours')}`],
      [t('Next pickup'), p.nextSlot ? dateTime(p.nextSlot) : t('No pickup windows available')],
      [t('Open windows'), String(p.openSlots)]
    ]),
    !role || role === 'CUSTOMER'
      ? button(t('Book pickup'), () => { location.hash = role ? '#/book/' + p.id : '#/login'; })
      : null);
}

export async function laundries(view) {
  const [providers, meta] = await Promise.all([api('/providers'), api('/meta')]);
  const role = session.user?.role;
  const grid = h('div', { class: 'grid' });
  const note = h('div', { class: 'notice', hidden: true });

  async function show() {
    if (!origin) {
      grid.replaceChildren(...providers.map(p => providerCard(p, null, role)));
      return;
    }
    const result = await api('/providers/nearby', { method: 'POST', body: origin });
    note.hidden = false;
    note.textContent = result.outsideArea
      ? t('You are outside our Jeddah service area. Laundries are listed by distance.')
      : t('Sorted by the best match: distance, price, turnaround and earliest pickup.');
    grid.replaceChildren(...result.providers.map(
      rank => providerCard(providers.find(p => p.id === rank.id), rank, role)));
  }

  const district = h('select', { 'aria-label': t('District'), onchange: e => {
    origin = e.target.value ? { district: e.target.value } : null;
    if (!origin) note.hidden = true;
    run(null, show);
  } }, h('option', { value: '' }, t('Or choose your district')),
    meta.districts.map(d => h('option', { value: d, selected: origin?.district === d }, d)));

  const locate = button('📍 ' + t('Use my current location'), btn => {
    const failed = () => toast(t('Location is not available. Choose your district instead.'), true);
    if (!navigator.geolocation) { failed(); return; }
    btn.disabled = true;
    navigator.geolocation.getCurrentPosition(position => {
      btn.disabled = false;
      district.value = '';
      origin = { latitude: position.coords.latitude, longitude: position.coords.longitude };
      run(null, show);
    }, () => { btn.disabled = false; failed(); }, { timeout: 10000, maximumAge: 300000 });
  });

  view.replaceChildren(
    h('section', { class: 'hero' },
      h('h1', {}, t('Laundry picked up, washed and back at your door')),
      h('p', {}, t('Choose a partner laundry or our own Ghasla Go facility. One fixed price per bag, pickup and return included. Pay cash on return.')),
      h('div', { class: 'route' }, ['Pickup window', 'Driver collects and tags', 'Wash, dry, fold', 'Return with your code']
        .map((s, i) => h('span', {}, `${i + 1}. ${t(s)}`)))),
    h('div', { class: 'stack' },
      h('div', { class: 'card stack' }, h('h2', {}, t('Find the closest laundry')),
        h('div', { class: 'two' }, locate, district),
        h('p', { class: 'muted' }, t('Your location is used only to sort this list and is not saved.'))),
      note, grid,
      h('div', { class: 'card row between' }, h('strong', {}, t('Do you own a laundry?')),
        h('a', { class: 'btn ghost', href: '#/partner' }, t('Join Ghasla Go')))));
  await show();
}

export async function book(view, providerId) {
  const [providers, slots, meta] = await Promise.all(
    [api('/providers'), api(`/providers/${providerId}/slots`), api('/meta')]);
  const p = providers.find(x => String(x.id) === providerId);
  if (!p) { location.hash = '#/'; return; }
  const requestId = uuid();
  const total = h('strong', { class: 'price' }, money(p.pricePerBag));
  const pending = h('div', { class: 'alert', hidden: true },
    t('Booking is pending. Press retry; you will not be booked twice.'));
  const submit = h('button', { class: 'btn', type: 'submit' }, t('Confirm booking'));

  const form = h('form', { class: 'form card', onsubmit: async e => {
    e.preventDefault();
    const data = formData(form);
    submit.disabled = true;
    try {
      // The same request ID is reused on retry, so the server returns the original booking.
      const order = await api('/customer/orders', { method: 'POST', body: {
        ...data, requestId, providerId: p.id, slotId: Number(data.slotId), bagCount: Number(data.bagCount) } });
      location.hash = '#/orders/' + order.reference;
    } catch (error) {
      pending.hidden = !error.retryable;
      if (error.retryable) submit.textContent = t('Retry');
      toast(error.message, true);
    } finally {
      submit.disabled = false;
    }
  } },
    field(t('Pickup window'), h('select', { name: 'slotId', required: true },
      slots.map(s => h('option', { value: s.id }, `${slotText(s.startsAt, s.endsAt)} (${s.remaining})`)))),
    field(`${t('Number of bags')} (1–${p.bagLimit})`, h('input', { name: 'bagCount', type: 'number', min: 1,
      max: p.bagLimit, step: 1, value: 1, required: true,
      oninput: e => { total.textContent = money(p.pricePerBag * (Number(e.target.value) || 0)); } })),
    h('div', { class: 'two' },
      field(t('City'), h('input', { name: 'city', value: meta.city, required: true, maxLength: 40 })),
      field(t('District'), h('select', { name: 'district', required: true },
        meta.districts.map(d => h('option', { value: d }, d))))),
    h('div', { class: 'two' },
      field(t('Street'), h('input', { name: 'street', required: true, minLength: 3, maxLength: 120 })),
      field(t('Building number'), h('input', { name: 'buildingNumber', required: true, inputMode: 'numeric',
        pattern: '\\d{1,6}[A-Za-z]?' }))),
    field(t('Notes for the driver (optional)'), h('textarea', { name: 'notes', maxLength: 200 })),
    h('div', { class: 'row between' }, h('span', {}, t('Total')), total),
    pending, submit);

  view.replaceChildren(h('div', { class: 'narrow stack' },
    h('a', { href: '#/', class: 'muted' }, '← ' + t('Back')),
    h('h1', {}, p.name), h('p', { class: 'muted' }, `${typeLabel(p.type)} · ${money(p.pricePerBag)} ${t('per bag')}`),
    slots.length ? form : h('div', { class: 'alert' }, t('No pickup windows available'))));
}

const STEPS = ['BOOKED', 'COLLECTED', 'AT_LAUNDRY', 'READY_FOR_RETURN', 'OUT_FOR_RETURN', 'DELIVERED'];
const STEP_LABELS = ['Booked', 'Collected', 'At laundry', 'Ready for return', 'Out for return', 'Delivered'];

function progress(status) {
  const current = STEPS.indexOf(status);
  if (current < 0) return null;
  return h('ol', { class: 'steps' }, STEPS.map((s, i) => h('li', {
    class: (i <= current ? 'done' : '') + (i === current ? ' now' : ''),
    'aria-current': i === current ? 'step' : null }, t(STEP_LABELS[i]))));
}

export async function orders(view) {
  const list = await api('/customer/orders');
  view.replaceChildren(h('h1', {}, t('My orders')),
    list.length === 0 ? h('p', { class: 'muted' }, t('No orders yet.')) :
      h('div', { class: 'grid' }, list.map(o => h('article', { class: 'card' },
        h('div', { class: 'row between' }, h('strong', {}, o.reference), badge(o.status, o.statusLabel)),
        h('h3', {}, o.providerName),
        h('p', { class: 'muted' }, `${slotText(o.pickupStart, o.pickupEnd)} · ${o.bagCount} ${t('bags')} · ${money(o.total)}`),
        h('a', { class: 'btn ghost', href: '#/orders/' + o.reference }, t('View order'))))));
}

export async function order(view, reference) {
  const o = await api('/customer/orders/' + encodeURIComponent(reference));
  const reload = () => order(view, reference);
  view.replaceChildren(h('div', { class: 'stack' },
    h('div', { class: 'row between' },
      h('div', {}, h('a', { href: '#/orders', class: 'muted' }, '← ' + t('My orders')),
        h('h1', {}, o.reference), badge(o.status, o.statusLabel)),
      button(t('Refresh'), b => run(b, reload), 'ghost')),
    h('div', { class: 'card' }, progress(o.status)),
    o.returnCode ? h('div', { class: 'card stack' }, h('h2', {}, t('Your return code')),
      h('div', { class: 'code' }, o.returnCode),
      h('p', { class: 'muted' }, t('Give it to the driver only when you receive your bags.'))) : null,
    h('div', { class: 'grid' },
      h('div', { class: 'card' }, h('h2', {}, t('Details')),
        facts([
          [t('Laundry'), `${o.providerName} (${typeLabel(o.providerType)})`],
          [t('Pickup window'), slotText(o.pickupStart, o.pickupEnd)],
          [t('Number of bags'), String(o.bagCount)],
          [t('Total'), money(o.total)],
          o.address ? [t('Address'), `${o.address}, ${o.district}`] : null,
          o.tags.length ? [t('Bag tags'), h('span', { class: 'row' }, o.tags.map(x => h('span', { class: 'tag' }, x)))] : null
        ]),
        o.canCancel ? button(t('Cancel order'), b => confirm(t('Cancel this order?'))
          && run(b, () => api(`/customer/orders/${o.reference}/cancel`, { method: 'POST' }), reload), 'danger') : null),
      h('div', { class: 'card' }, h('h2', {}, t('Timeline')),
        h('ul', { class: 'timeline' }, o.timeline.map(e => h('li', {}, h('strong', {}, t(e.label)),
          h('div', { class: 'muted' }, dateTime(e.at)))))))));
}

export async function account(view) {
  const user = await api('/auth/me');
  const save = h('button', { class: 'btn', type: 'submit' }, t('Save'));
  const form = h('form', { class: 'form card', onsubmit: e => {
    e.preventDefault();
    run(save, () => api('/customer/profile', { method: 'PUT', body: formData(form) }),
      updated => { session.update(updated); toast(t('Saved')); });
  } },
    field(t('Full name'), h('input', { name: 'fullName', value: user.fullName, required: true, maxLength: 100 })),
    field(t('Mobile number'), h('input', { name: 'phone', value: user.phone || '', required: true, pattern: '05\\d{8}' })),
    save);
  view.replaceChildren(h('div', { class: 'narrow stack' }, h('h1', {}, t('My account')),
    h('p', { class: 'muted' }, user.email), form,
    user.deletionRequested
      ? h('div', { class: 'notice' }, t('Deletion requested. Your personal details are removed after open orders close.'))
      : button(t('Delete my account'), b => confirm(t('Request deletion of your account?'))
        && run(b, () => api('/customer/deletion-request', { method: 'POST' }), () => account(view)), 'danger')));
}
