import { t } from './i18n.js';
import { h, api, button, field, facts, slotText, run, idempotent, tagInput, session, toast } from './core.js';

const CACHE = 'gg.jobs';

export async function jobs(view) {
  const banner = document.getElementById('offline');
  let list;
  try {
    list = await api('/driver/jobs');
    sessionStorage.setItem(CACHE, JSON.stringify(list));
    banner.hidden = true;
  } catch (error) {
    if (!error.retryable) throw error;
    // Offline: keep the last confirmed job instructions readable (FR-11).
    list = JSON.parse(sessionStorage.getItem(CACHE) || '[]');
    banner.textContent = t('You are offline. Showing the last confirmed jobs.');
    banner.hidden = false;
  }
  const reload = () => jobs(view);
  view.replaceChildren(h('div', { class: 'narrow stack' },
    h('div', { class: 'row between' }, h('h1', {}, t('My jobs')), button(t('Refresh'), b => run(b, reload), 'ghost')),
    h('p', { class: 'muted' }, session.user.fullName),
    list.length === 0 ? h('p', { class: 'muted' }, t('No open jobs. Refresh to check again.')) :
      list.map(job => card(job, reload))));
}

function card(job, reload) {
  const pickup = job.leg === 'PICKUP';
  const holding = job.status === 'IN_CUSTODY';
  const returning = job.status === 'RETURNING_TO_LAUNDRY';
  const send = (action, body) => idempotent(`${job.tripId}.${action}`, eventId =>
    api(`/driver/trips/${job.tripId}/${action}`, { method: 'POST', body: { eventId, ...body } }));

  const node = h('article', { class: 'card stack' },
    h('div', { class: 'row between' },
      h('span', { class: 'badge' + (pickup ? '' : ' olive') }, t(pickup ? 'Pickup' : 'Return')),
      h('strong', {}, job.reference)),
    facts([
      [t('Address'), `${job.address}, ${job.district}, Jeddah`],
      job.notes ? [t('Details'), job.notes] : null,
      [t('Laundry'), `${job.laundryName} — ${job.laundryLocation}`],
      [t('Pickup window'), slotText(job.pickupStart, job.pickupEnd)],
      [t('Number of bags'), String(job.bagCount)],
      pickup ? null : [t('Total'), job.total + ' SAR']
    ]),
    h('a', { class: 'btn ghost', target: '_blank', rel: 'noopener noreferrer',
      href: 'https://www.google.com/maps/search/?api=1&query=' + encodeURIComponent(`${job.address}, ${job.district}, Jeddah`) },
      t('Directions')),
    job.holdReason ? h('div', { class: 'alert' }, `${t('Reported issue')}: ${job.holdReason}`) : null);

  if (returning) {
    node.append(h('div', { class: 'alert' },
      t('Take the bags back to the laundry. You are responsible until staff scan them in.')));
  } else if (pickup && holding) {
    node.append(h('div', { class: 'notice' }, t('Waiting for laundry intake.')));
  } else {
    node.append(handoff(job, send, reload));
    node.append(report(t('Report a failed attempt'), reason => send('fail', { reason }), reload));
  }
  node.append(report(t('Report a tag problem'), reason => send('mismatch', { reason }), reload));
  return node;
}

function handoff(job, send, reload) {
  const delivering = job.leg === 'RETURN' && job.status === 'IN_CUSTODY';
  const confirmButton = h('button', { type: 'button', class: 'btn', disabled: true },
    t(delivering ? 'Confirm delivery' : job.leg === 'PICKUP' ? 'Confirm pickup' : 'Confirm collection from laundry'));
  const status = h('div', { class: 'muted' }, `0 / ${job.bagCount}`);

  // The server compares the tags and flags mismatches before the driver can confirm.
  const scanner = tagInput(async (tags, markBad) => {
    confirmButton.disabled = true;
    try {
      const check = await api(`/driver/trips/${job.tripId}/check-tags`, { method: 'POST', body: { tags } });
      markBad(check.unexpected);
      status.textContent = `${check.matched.length} / ${job.bagCount}`
        + (check.unexpected.length ? ` · ✕ ${check.unexpected.join(', ')}` : '');
      confirmButton.disabled = !check.complete;
    } catch (error) {
      if (!error.retryable) toast(error.message, true);
      else confirmButton.disabled = false; // offline: the server still verifies on confirm
    }
  });

  const code = h('input', { inputMode: 'numeric', maxLength: 6, autocomplete: 'off', pattern: '\\d{6}' });
  const cash = h('input', { type: 'checkbox' });
  confirmButton.addEventListener('click', () => run(confirmButton, () => delivering
    ? send('deliver', { tags: scanner.tags(), code: code.value.trim(), cashCollected: cash.checked })
    : send('collect', { tags: scanner.tags() }), reload));

  return h('div', { class: 'form' }, scanner.node, status,
    delivering ? [field(t('Return code'), code),
      h('label', { class: 'check' }, cash, `${t('Cash collected')} (${job.total} SAR)`)] : null,
    confirmButton);
}

function report(title, send, reload) {
  const reason = h('input', { maxLength: 200, 'aria-label': t('What happened?'), placeholder: t('What happened?') });
  return h('details', {}, h('summary', {}, title),
    h('div', { class: 'form' }, reason,
      button(t('Send report'), b => run(b, () => send(reason.value.trim()), reload), 'danger')));
}
