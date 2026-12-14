import { t } from './i18n.js';
import { h, api } from './core.js';

// Proposed monthly plans; the team sets the real prices. Payment is arranged outside the app.
const PLANS = [
  ['Basic', 199, ['Your own listing page', 'Up to 50 orders a month', 'Bag tag tracking']],
  ['Plus', 399, ['Your own listing page', 'Up to 200 orders a month', 'Bag tag tracking']],
  ['Premium', 699, ['Your own listing page', 'Unlimited orders', 'Bag tag tracking', 'Priority support']]
];

export async function partner(view) {
  const { partnerEmail } = await api('/meta');
  const subject = encodeURIComponent('Ghasla Go partner request');
  view.replaceChildren(h('div', { class: 'stack' },
    h('h1', {}, t('Join Ghasla Go')),
    h('p', {}, t('Get pickup and delivery orders through Ghasla Go for a monthly subscription.')),
    h('div', { class: 'grid' }, PLANS.map(([name, price, items]) => h('article', { class: 'card plan' },
      h('h3', {}, t(name)),
      h('div', {}, h('span', { class: 'price' }, String(price)), ' ', h('span', { class: 'muted' }, t('SAR / month'))),
      h('ul', {}, items.map(item => h('li', {}, t(item))))))),
    h('p', { class: 'muted' }, t('Proposed plans. Final prices are agreed by email; no online payment in the pilot.')),
    h('div', { class: 'card stack' }, h('h2', {}, t('Contact us')),
      h('p', {}, t('Send your laundry name, district and phone number to:')),
      h('strong', {}, h('bdi', {}, partnerEmail)),
      h('a', { class: 'btn', href: `mailto:${partnerEmail}?subject=${subject}` }, t('Email us')))));
}
