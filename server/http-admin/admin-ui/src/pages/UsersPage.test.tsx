import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { UserSummary } from '../api';
import { fakeApi, type Call } from '../test/fakeApi';
import { assignment, user } from '../test/fixtures';
import { UsersPage } from './UsersPage';

async function rowOf(email: string) {
  return (await screen.findByRole('link', { name: email })).closest('tr')!;
}

describe('UsersPage', () => {
  it('lists the users with role, devices and assigned projects', async () => {
    fakeApi({
      'GET /api/users': [
        user({ email: 'luca@example.com', name: 'Luca', isSuperAdmin: true, projects: 2, devices: 3, devicesOnline: 1 }),
        user({ email: 'anna@example.com' }),
      ],
      'GET /api/assignments': [assignment({ viewer: 'anna@example.com', owner: 'luca@example.com', control: false })],
    });
    render(<UsersPage />);

    const luca = await rowOf('luca@example.com');
    expect(within(luca).getByText('admin')).toBeInTheDocument();
    expect(within(luca).getByText('Luca')).toBeInTheDocument();
    expect(within(luca).getByText('1 / 3')).toBeInTheDocument();
    expect(await within(luca).findByText('1 assigned to others')).toBeInTheDocument();

    const anna = await rowOf('anna@example.com');
    expect(within(anna).queryByText('admin')).not.toBeInTheDocument();
    expect(within(anna).getByText('Home')).toBeInTheDocument();
    expect(within(anna).getByText('· view only')).toBeInTheDocument();
  });

  it('does not send a new user when the two passwords differ', async () => {
    const server = fakeApi({ 'GET /api/users': [], 'GET /api/assignments': [] });
    const ui = userEvent.setup();
    render(<UsersPage />);

    await ui.click(screen.getByRole('button', { name: 'New user' }));
    await ui.type(screen.getByLabelText('Email'), 'new@example.com');
    await ui.type(screen.getByLabelText('Password'), 'password-one');
    await ui.type(screen.getByLabelText('Repeat password'), 'password-two');
    await ui.click(screen.getByRole('button', { name: 'Create user' }));

    expect(await screen.findByText('The two passwords do not match.')).toBeInTheDocument();
    expect(server.find('POST', '/users')).toHaveLength(0);
  });

  it('creates a user and shows it in the list', async () => {
    let users: UserSummary[] = [];
    const server = fakeApi({
      'GET /api/users': () => users,
      'GET /api/assignments': [],
      'POST /api/users': (call: Call) => {
        users = [user({ email: (call.body as { email: string }).email })];
        return users[0];
      },
    });
    const ui = userEvent.setup();
    render(<UsersPage />);

    await ui.click(screen.getByRole('button', { name: 'New user' }));
    await ui.type(screen.getByLabelText('Email'), 'new@example.com');
    await ui.type(screen.getByLabelText('Password'), 'password-one');
    await ui.type(screen.getByLabelText('Repeat password'), 'password-one');
    await ui.click(screen.getByLabelText('Administrator (can open this panel)'));
    await ui.click(screen.getByRole('button', { name: 'Create user' }));

    expect(await screen.findByText(/User new@example.com created/)).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'new@example.com' })).toBeInTheDocument();
    expect(server.find('POST', '/users')[0].body).toEqual({
      email: 'new@example.com',
      password: 'password-one',
      name: '',
      isSuperAdmin: true,
    });
    expect(screen.queryByRole('button', { name: 'Create user' })).not.toBeInTheDocument();
  });
});
