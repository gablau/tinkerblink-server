import { describe, expect, it } from 'vitest';
import { api, ApiError, assignments, login, loginHash, logout, shareLinks } from './api';
import { fakeApi, Reply } from './test/fakeApi';

describe('loginHash', () => {
  it('is the hash the server checks (same value as SHA256UtilTest)', async () => {
    expect(await loginHash('test@gmail.com', '123')).toBe('/pyQf3JCj5XoczfsYJ4LUb+y0DONGMl/AFzLiBTo8LA=');
  });

  it('does not depend on the case of the email', async () => {
    expect(await loginHash('Test@Gmail.COM', '123')).toBe(await loginHash('test@gmail.com', '123'));
  });
});

describe('login', () => {
  it('sends the hash with the normalized email, never the password, then reads the session', async () => {
    const server = fakeApi({ 'POST /login': {}, 'GET /api/session': { email: 'admin@example.com' } });

    expect(await login('  Admin@Example.com ', 'secret-pass')).toEqual({ email: 'admin@example.com' });

    const [form, session] = server.calls;
    expect(form.method).toBe('POST');
    expect(form.path).toBe('/admin/login');
    expect(form.body).toEqual({
      email: 'admin@example.com',
      password: await loginHash('admin@example.com', 'secret-pass'),
    });
    expect(session.path).toBe('/admin/api/session');
    expect(JSON.stringify(server.calls)).not.toContain('secret-pass');
  });

  it('explains a refused login', async () => {
    fakeApi({ 'POST /login': {}, 'GET /api/session': new Reply(401) });

    await expect(login('user@example.com', 'wrong-pass'))
      .rejects.toThrow('Wrong email or password, or the user is not an administrator.');
  });

  it('logs out with a POST', async () => {
    const server = fakeApi({ 'POST /logout': {} });
    await logout();
    expect(server.find('POST', '/admin/logout')).toHaveLength(1);
  });
});

describe('requests', () => {
  it('marks every change with the CSRF header and reads without it', async () => {
    const server = fakeApi({ 'GET /api/users': [], 'DELETE /api/users/luca%2Bhome%40example.com': {} });

    await api.users();
    await api.deleteUser('luca+home@example.com');

    const [read, change] = server.calls;
    expect(read.headers['X-Requested-With']).toBeUndefined();
    expect(change.headers['X-Requested-With']).toBe('blynk-admin');
  });

  it('sends the data as JSON', async () => {
    const server = fakeApi({ 'POST /api/assignments': {} });

    await assignments.assign('anna@example.com', 'luca@example.com', 3, false);

    const [call] = server.calls;
    expect(call.headers['Content-Type']).toBe('application/json');
    expect(call.body).toEqual({ viewer: 'anna@example.com', owner: 'luca@example.com', dashId: 3, control: false });
  });

  it('encodes emails and tokens in the paths', async () => {
    const server = fakeApi({});

    await api.projects('a/b@example.com').catch(() => {});
    await shareLinks.remove('../x').catch(() => {});

    expect(server.calls.map((c) => c.path)).toEqual([
      '/admin/api/users/a%2Fb%40example.com/projects',
      '/admin/api/sharelinks/..%2Fx',
    ]);
  });

  it('uses the text of an error as the message', async () => {
    fakeApi({ 'POST /api/users': new Reply(400, 'User already exists.\n') });

    const error = await api.createUser({ email: 'a@example.com', password: 'password1', name: '', isSuperAdmin: false })
      .catch((e: unknown) => e);

    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status: 400, message: 'User already exists.' });
  });

  it('has a message for the errors without text', async () => {
    fakeApi({ 'GET /api/status': new Reply(500), 'GET /api/session': new Reply(401) });

    await expect(api.users()).rejects.toThrow('Not found (it may have been deleted).');
    await expect(api.status()).rejects.toThrow('Server error (500).');
    await expect(api.session()).rejects.toThrow('Session expired: please log in again.');
  });
});
