import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { App } from './App';
import { fakeApi, Reply } from './test/fakeApi';
import { user } from './test/fixtures';

const ADMIN = 'admin@example.com';

// what the users page asks for once logged in
const usersPage = {
  'GET /api/users': [user({ email: ADMIN, isSuperAdmin: true })],
  'GET /api/assignments': [],
};

describe('App', () => {
  it('without a session shows the login with the TinkerBlink icon', async () => {
    fakeApi({ 'GET /api/session': new Reply(401) });
    render(<App />);

    expect(await screen.findByRole('button', { name: 'Log in' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'TinkerBlink' })).toBeInTheDocument();
    expect(document.querySelector('.login img.logo')).toHaveAttribute('src', expect.stringContaining('tinkerblink'));
  });

  it('logs in and opens the users, with the icon in the header', async () => {
    let loggedIn = false;
    fakeApi({
      'GET /api/session': () => (loggedIn ? { email: ADMIN } : new Reply(401)),
      'POST /login': () => {
        loggedIn = true;
        return {};
      },
      ...usersPage,
    });
    const ui = userEvent.setup();
    render(<App />);

    await ui.type(await screen.findByLabelText('Email'), ADMIN);
    await ui.type(screen.getByLabelText('Password'), 'secret-pass');
    await ui.click(screen.getByRole('button', { name: 'Log in' }));

    expect(await screen.findByText('TinkerBlink · administration')).toBeInTheDocument();
    expect(document.querySelector('.topbar img.logo')).toHaveAttribute('src', expect.stringContaining('tinkerblink'));
    expect(screen.getByRole('link', { name: 'Users' })).toHaveClass('active');
    expect(await screen.findByRole('link', { name: ADMIN })).toBeInTheDocument();
  });

  it('shows the error of a refused login and stays on the login', async () => {
    fakeApi({ 'GET /api/session': new Reply(401), 'POST /login': {} });
    const ui = userEvent.setup();
    render(<App />);

    await ui.type(await screen.findByLabelText('Email'), 'user@example.com');
    await ui.type(screen.getByLabelText('Password'), 'wrong-pass');
    await ui.click(screen.getByRole('button', { name: 'Log in' }));

    expect(await screen.findByText('Wrong email or password, or the user is not an administrator.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Log in' })).toBeEnabled();
  });

  it('logs out', async () => {
    const server = fakeApi({ 'GET /api/session': { email: ADMIN }, 'POST /logout': {}, ...usersPage });
    const ui = userEvent.setup();
    render(<App />);

    await ui.click(await screen.findByRole('button', { name: 'Log out' }));

    expect(await screen.findByRole('button', { name: 'Log in' })).toBeInTheDocument();
    expect(server.find('POST', '/admin/logout')).toHaveLength(1);
  });

  it('goes back to the login when the session expires while working', async () => {
    fakeApi({ 'GET /api/session': { email: ADMIN }, 'GET /api/users': new Reply(401), 'GET /api/assignments': [] });
    render(<App />);

    expect(await screen.findByRole('button', { name: 'Log in' })).toBeInTheDocument();
  });

  it('shows a server error instead of the login', async () => {
    fakeApi({ 'GET /api/session': new Reply(500) });
    render(<App />);

    expect(await screen.findByText('Server error (500).')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Log in' })).not.toBeInTheDocument();
  });

  it('opens the page in the address', async () => {
    window.location.hash = '#/config';
    fakeApi({ 'GET /api/session': { email: ADMIN }, 'GET /api/config': [] });
    render(<App />);

    expect(await screen.findByRole('heading', { name: 'Configuration' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Configuration' })).toHaveClass('active');
  });
});
