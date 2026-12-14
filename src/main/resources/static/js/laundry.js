import { t } from './i18n.js';
import { h, api, button, field, facts, badge, slotText, run, idempotent, tagInput, formData, toast, session }
  from './core.js';

export async function board(view) {
  const list = await api('/laundry/orders');
  const reload = () => board(view);
  view.replaceChildren(
    h('div', { class: 'row between' },
      h('div', {}, h('h1', {}, session.user.providerName), h('p', { class: 'muted' }, session.user.fullName)),
      button(t('Refresh'), b => run(b, reload), 'ghost')),
    list.length === 0 ? h('p', { class: 'muted' }, t('No orders for your laundry.')) :
      h('div', { class: 'grid' }, list.map(o => card(o, reload))));
}

function card(o, reload) {
  const send = (action, body) => idempotent(`${o.reference}.${action}`, eventId =>
    api(`/laundry/orders/${o.reference}/${action}`, { method: 'POST', body: { eventId, ...body } }));
  const node = h('article', { class: 'card stack' },
    h('div', { class: 'row between' }, h('strong', {}, o.reference), badge(o.status, o.statusLabel)),
    facts([
      [t('Number of bags'), String(o.bagCount)],
      [t('Pickup window'), slotText(o.pickupStart, o.pickupEnd)],
      o.tags.length ? [t('Bag tags'), h('span', { class: 'row' }, o.tags.map(x => h('span', { class: 'tag' }, x)))] : null
    ]),
    o.holdReason ? h('div', { class: 'alert' }, `${t('Reported issue')}: ${o.holdReason}`) : null);

  const scanThen = (label, action) => {
    const scanner = tagInput();
    node.append(scanner.node, button(t(label), b => run(b, () => send(action, { tags: scanner.tags() }), reload)));
  };

  if (o.status === 'COLLECTED') scanThen('Confirm intake', 'intake');
  if (o.status === 'OUT_FOR_RETURN' && o.returningToLaundry) scanThen('Check returned bags back in', 'check-in');
  if (o.status === 'AT_LAUNDRY') {
    const checks = [['washed', 'Washed'], ['dried', 'Dried'], ['folded', 'Folded'], ['packed', 'Packed']]
      .map(([name, label]) => [name, h('input', { type: 'checkbox' }), label]);
    node.append(
      h('div', {}, checks.map(([, box, label]) => h('label', { class: 'check' }, box, t(label)))),
      button(t('Mark ready for return'), b => run(b, () => send('ready',
        Object.fromEntries(checks.map(([name, box]) => [name, box.checked]))), reload)));
  }
  if (o.status !== 'DELIVERED' && o.status !== 'BOOKED') {
    const reason = h('input', { maxLength: 200, 'aria-label': t('What happened?'), placeholder: t('What happened?') });
    node.append(h('details', {}, h('summary', {}, t('Report a tag problem')),
      h('div', { class: 'form' }, reason,
        button(t('Send report'), b => run(b, () => send('mismatch', { reason: reason.value.trim() }), reload), 'danger'))));
  }
  return node;
}

export async function listing(view) {
  const p = await api('/laundry/listing');
  const save = h('button', { class: 'btn', type: 'submit' }, t('Save'));
  const number = (name, value, props) => h('input', { name, value, type: 'number', required: true, ...props });
  const form = h('form', { class: 'form card', onsubmit: e => {
    e.preventDefault();
    run(save, () => api('/laundry/listing', { method: 'PUT', body: formData(form) }), () => toast(t('Saved')));
  } },
    field(t('Service'), h('input', { name: 'service', value: p.service, required: true, maxLength: 80 })),
    field(t('Description'), h('textarea', { name: 'description', maxLength: 500 }, p.description || '')),
    h('div', { class: 'two' },
      field(t('Bag limit'), number('bagLimit', p.bagLimit, { min: 1, max: 20 })),
      field(t('Price per bag (SAR)'), number('pricePerBag', p.pricePerBag, { min: 1, max: 1000, step: '0.01' })),
      field(t('Turnaround (hours)'), number('turnaroundHours', p.turnaroundHours, { min: 4, max: 168 }))),
    save);
  view.replaceChildren(h('div', { class: 'narrow stack' }, h('h1', {}, p.name), form));
}
