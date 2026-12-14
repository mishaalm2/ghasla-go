import { t } from './i18n.js';
import { h, api, button, field, facts, badge, money, dateTime, slotText, run } from './core.js';

export async function board(view) {
  const [list, drivers] = await Promise.all([api('/dispatch/orders'), api('/dispatch/drivers')]);
  const slotsByProvider = {};
  await Promise.all([...new Set(list.filter(o => o.status === 'BOOKED').map(o => o.providerId))]
    .map(async id => { slotsByProvider[id] = await api(`/providers/${id}/slots`); }));
  const reload = () => board(view);
  view.replaceChildren(
    h('div', { class: 'row between' }, h('h1', {}, t('Active orders')), button(t('Refresh'), b => run(b, reload), 'ghost')),
    list.length === 0 ? h('p', { class: 'muted' }, t('No active orders.')) :
      h('div', { class: 'stack' }, list.map(o => card(o, drivers, slotsByProvider[o.providerId] || [], reload))));
}

function card(o, drivers, slots, reload) {
  const post = (action, body) => api(`/dispatch/orders/${o.reference}/${action}`, { method: 'POST', body });
  const trip = o.openTrip;
  const node = h('article', { class: 'card stack' },
    h('div', { class: 'row between' }, h('strong', {}, `${o.reference} · ${o.providerName}`), badge(o.status, o.statusLabel)),
    facts([
      [t('Address'), `${o.address}, ${o.district}`],
      [t('Pickup window'), slotText(o.pickupStart, o.pickupEnd)],
      [t('Number of bags'), `${o.bagCount} · ${money(o.total)}`],
      [t('Custodian'), t(o.custodian)],
      [t('Driver'), trip ? `${trip.driverName} · ${t(trip.leg === 'PICKUP' ? 'Pickup' : 'Return')} · ${trip.status}` : t('Not assigned')],
      o.tags.length ? [t('Bag tags'), o.tags.join(', ')] : null
    ]),
    o.holdReason ? h('div', { class: 'alert' }, `${t('Reported issue')}: ${o.holdReason}`) : null);

  const assignable = (o.status === 'BOOKED' || o.status === 'READY_FOR_RETURN') && (!trip || trip.status === 'ASSIGNED');
  if (assignable) {
    const select = h('select', { 'aria-label': t('Driver') }, drivers.map(d => h('option',
      { value: d.id, disabled: !d.available }, d.name + (d.available ? '' : ` (${t('busy')})`))));
    const free = drivers.find(d => d.available);
    if (free) select.value = String(free.id);
    node.append(h('div', { class: 'two' }, select,
      button(t('Assign'), b => run(b, () => post('assign', { driverId: Number(select.value) }), reload))));
  }
  if (o.status === 'BOOKED') {
    const slotSelect = h('select', {}, slots.map(s => h('option', { value: s.id }, slotText(s.startsAt, s.endsAt))));
    node.append(h('details', {}, h('summary', {}, t('Reschedule')),
      h('div', { class: 'form' }, field(t('New pickup window'), slotSelect),
        button(t('Reschedule'), b => run(b, () => post('reschedule', { slotId: Number(slotSelect.value) }), reload), 'ghost'),
        button(t('Cancel with customer agreement'), b => confirm(t('Cancel this order?'))
          && run(b, () => post('cancel'), reload), 'danger'))));
  }
  if (o.codeLocked) node.append(button(t('Reset return code attempts'), b => run(b, () => post('reset-code'), reload), 'ghost'));
  if (o.holdReason) node.append(button(t('Resolve reported issue'), b => run(b, () => post('resolve-incident'), reload), 'ghost'));

  node.append(h('details', {}, h('summary', {}, t('Custody history')),
    h('div', { class: 'scroll' }, h('table', {},
      h('tr', {}, ['Time', 'Event', 'By', 'Details'].map(x => h('th', {}, t(x)))),
      o.history.map(e => h('tr', {}, h('td', {}, dateTime(e.at)), h('td', {}, t(e.label)), h('td', {}, e.actor),
        h('td', {}, [e.tags, e.note].filter(Boolean).join(' · '))))))));
  return node;
}
