import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { fakeApi, Reply } from '../test/fakeApi';
import { device, project, user } from '../test/fixtures';
import { UserPage } from './UserPage';

const ADMIN = 'admin@example.com';
const LUCA = '/api/users/luca%40example.com';
const TOKEN = `${LUCA}/projects/1/devices/0/token`;

function server(routes: Record<string, unknown> = {}) {
  return fakeApi({
    'GET /api/users': [user({ email: ADMIN, isSuperAdmin: true }), user({ email: 'luca@example.com', name: 'Luca' })],
    'GET /api/users/admin%40example.com/projects': [],
    [`GET ${LUCA}/projects`]: [project({ id: 1, name: 'Home', devices: [device({ id: 0, name: 'Boiler' })] })],
    'GET /api/assignments': [],
    'GET /api/sharelinks': [],
    ...routes,
  });
}

function renderUser(email: string) {
  render(<UserPage email={email} adminEmail={ADMIN} />);
  return userEvent.setup();
}

describe('UserPage', () => {
  it('shows the projects and the devices of the user', async () => {
    server();
    renderUser('luca@example.com');

    expect(await screen.findByRole('heading', { name: 'Home' })).toBeInTheDocument();
    expect(screen.getByText('Boiler')).toBeInTheDocument();
    expect(screen.getByText('ESP8266 · Wi-Fi')).toBeInTheDocument();
    expect(screen.getByText('offline')).toBeInTheDocument();
  });

  it('says when the user does not exist', async () => {
    server();
    renderUser('nobody@example.com');

    expect(await screen.findByText('User not found.')).toBeInTheDocument();
  });

  it('does not let administrators delete themselves or drop their own rights', async () => {
    server();
    renderUser(ADMIN);

    expect(await screen.findByText('You cannot delete your own user.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Remove administrator rights' })).toBeDisabled();
  });

  it('makes a user administrator', async () => {
    const api = server({ [`PUT ${LUCA}/superadmin`]: user({ email: 'luca@example.com', isSuperAdmin: true }) });
    const ui = renderUser('luca@example.com');

    await ui.click(await screen.findByRole('button', { name: 'Make administrator' }));

    await waitFor(() => expect(api.find('PUT', '/superadmin')).toHaveLength(1));
    expect(api.find('PUT', '/superadmin')[0].body).toEqual({ isSuperAdmin: true });
  });

  it('deletes a user only after the email is typed', async () => {
    const api = server({ [`DELETE ${LUCA}`]: {} });
    const ui = renderUser('luca@example.com');

    await ui.click(await screen.findByRole('button', { name: 'Delete user…' }));
    const remove = screen.getByRole('button', { name: 'Delete permanently' });
    expect(remove).toBeDisabled();
    await ui.type(screen.getByLabelText('Type the email to confirm'), 'luca@example');
    expect(remove).toBeDisabled();
    await ui.type(screen.getByLabelText('Type the email to confirm'), '.com');
    await ui.click(remove);

    await waitFor(() => expect(window.location.hash).toBe('#/users'));
    expect(api.find('DELETE', '/users/luca%40example.com')).toHaveLength(1);
  });

  it('changes the password only when the two match', async () => {
    const api = server({ [`PUT ${LUCA}/password`]: user({ email: 'luca@example.com' }) });
    const ui = renderUser('luca@example.com');

    await ui.type(await screen.findByLabelText('New password'), 'new-password');
    await ui.type(screen.getByLabelText('Repeat password'), 'other-password');
    await ui.click(screen.getByRole('button', { name: 'Change password' }));
    expect(await screen.findByText('The two passwords do not match.')).toBeInTheDocument();
    expect(api.find('PUT', '/password')).toHaveLength(0);

    await ui.clear(screen.getByLabelText('Repeat password'));
    await ui.type(screen.getByLabelText('Repeat password'), 'new-password');
    await ui.click(screen.getByRole('button', { name: 'Change password' }));

    expect(await screen.findByText('Password changed. Connected apps must log in again.')).toBeInTheDocument();
    expect(api.find('PUT', '/password')[0].body).toEqual({ password: 'new-password' });
    expect(screen.getByLabelText('New password')).toHaveValue('');
  });

  it('reads the token of a device only when asked, and hides it again', async () => {
    const api = server({ [`GET ${TOKEN}`]: { token: 'DeviceToken01' } });
    const ui = renderUser('luca@example.com');

    const show = await screen.findByRole('button', { name: 'Show' });
    expect(api.find('GET', '/token')).toHaveLength(0);
    await ui.click(show);
    expect(await screen.findByText('DeviceToken01')).toBeInTheDocument();

    await ui.click(screen.getByRole('button', { name: 'Hide' }));
    expect(screen.queryByText('DeviceToken01')).not.toBeInTheDocument();
  });

  it('regenerates a token only after the confirmation', async () => {
    const api = server({ [`POST ${TOKEN}`]: { token: 'DeviceToken02' } });
    const confirm = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true);
    const ui = renderUser('luca@example.com');

    await ui.click(await screen.findByRole('button', { name: 'Regenerate' }));
    expect(confirm).toHaveBeenCalledTimes(1);
    expect(api.find('POST', '/token')).toHaveLength(0);

    await ui.click(screen.getByRole('button', { name: 'Regenerate' }));
    expect(await screen.findByText('DeviceToken02')).toBeInTheDocument();
    expect(api.find('POST', '/token')).toHaveLength(1);
  });

  it('sets a chosen token, trimmed', async () => {
    const api = server({ [`PUT ${TOKEN}`]: { token: 'FlashedToken01' } });
    vi.spyOn(window, 'prompt').mockReturnValue('  FlashedToken01 ');
    const ui = renderUser('luca@example.com');

    await ui.click(await screen.findByRole('button', { name: 'Set…' }));

    expect(await screen.findByText('FlashedToken01')).toBeInTheDocument();
    expect(api.find('PUT', '/token')[0].body).toEqual({ token: 'FlashedToken01' });
  });

  it('shows the error of a refused token', async () => {
    server({ [`PUT ${TOKEN}`]: new Reply(400, 'Wrong token format.') });
    vi.spyOn(window, 'prompt').mockReturnValue('bad');
    const ui = renderUser('luca@example.com');

    await ui.click(await screen.findByRole('button', { name: 'Set…' }));

    expect(await screen.findByText('Wrong token format.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Show' })).toBeInTheDocument();
  });
});
