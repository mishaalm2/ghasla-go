import { t } from './i18n.js';
import { h, api, session, button, field, formData, toast, run } from './core.js';

export const HOME = { CUSTOMER: '#/', DRIVER: '#/driver', LAUNDRY_STAFF: '#/laundry', DISPATCHER: '#/dispatch' };

export async function login(view) {
  const meta = await api('/meta');
  const totp = field(t('Authenticator code'), h('input', { name: 'totp', inputMode: 'numeric', maxLength: 6,
    autocomplete: 'one-time-code' }));
  totp.hidden = true;
  const submit = h('button', { class: 'btn', type: 'submit' }, t('Sign in'));
  const email = h('input', { name: 'email', type: 'email', required: true, autocomplete: 'username' });
  const password = h('input', { name: 'password', type: 'password', required: true, autocomplete: 'current-password' });

  const form = h('form', { class: 'form card', onsubmit: async e => {
    e.preventDefault();
    submit.disabled = true;
    try {
      const result = await api('/auth/login', { method: 'POST', body: formData(form) });
      session.start(result.token, result.user);
      location.hash = HOME[result.user.role];
    } catch (error) {
      if (error.code === 'TOTP_REQUIRED') {
        totp.hidden = false;
        totp.querySelector('input').focus();
      }
      toast(error.message, true);
    } finally {
      submit.disabled = false;
    }
  } }, field(t('Email'), email), field(t('Password'), password), totp, submit,
    h('a', { href: '#/register' }, t('Create account')));

  view.replaceChildren(h('div', { class: 'narrow stack' }, h('h1', {}, t('Sign in')), form,
    meta.demo ? await demoAccounts(email, totp) : null));
}

// Only rendered when the server runs the local demo profile.
async function demoAccounts(email, totp) {
  const accounts = await api('/demo/accounts');
  return h('details', { class: 'card' }, h('summary', {}, t('Demo accounts (local demo only)')),
    h('p', { class: 'muted' }, 'Password: see ghasla.demo.password in application-demo.yml'),
    h('table', {}, accounts.map(a => h('tr', {},
      h('td', {}, a.email, h('div', { class: 'muted' }, a.role + (a.provider ? ' · ' + a.provider : ''))),
      h('td', {}, button(t('Fill'), async () => {
        email.value = a.email;
        totp.hidden = !a.code;
        const fresh = (await api('/demo/accounts')).find(x => x.email === a.email);
        totp.querySelector('input').value = fresh.code || '';
      }, 'ghost small'))))));
}

export async function register(view) {
  const submit = h('button', { class: 'btn', type: 'submit' }, t('Create account'));
  const form = h('form', { class: 'form card', onsubmit: e => {
    e.preventDefault();
    const data = formData(form);
    run(submit, async () => {
      await api('/auth/register', { method: 'POST', body: data });
      const result = await api('/auth/login', { method: 'POST', body: { email: data.email, password: data.password } });
      session.start(result.token, result.user);
      location.hash = '#/';
    });
  } },
    field(t('Full name'), h('input', { name: 'fullName', required: true, maxLength: 100, autocomplete: 'name' })),
    field(t('Email'), h('input', { name: 'email', type: 'email', required: true, maxLength: 160 })),
    field(t('Mobile number'), h('input', { name: 'phone', required: true, pattern: '05\\d{8}', placeholder: '05XXXXXXXX' })),
    field(t('Password'), h('input', { name: 'password', type: 'password', required: true, minLength: 10,
      maxLength: 100, autocomplete: 'new-password' })),
    h('p', { class: 'muted' }, t('At least 10 characters.')), submit);
  view.replaceChildren(h('div', { class: 'narrow stack' }, h('h1', {}, t('Create account')), form));
}
