import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeApi } from '../test/fakeApi';
import { ConfigPage } from './ConfigPage';

describe('ConfigPage', () => {
  it('marks the secrets and does not search in their values', async () => {
    fakeApi({
      'GET /api/config': [
        { name: 'admin.pass', value: '********', masked: true },
        { name: 'server.host', value: 'blynk.example.com', masked: false },
        { name: 'ntfy.topic', value: '', masked: false },
      ],
    });
    const ui = userEvent.setup();
    render(<ConfigPage />);

    const secret = (await screen.findByText('admin.pass')).closest('tr')!;
    expect(secret).toHaveTextContent('secret');
    expect(screen.getByText('ntfy.topic').closest('tr')).toHaveTextContent('empty');

    const search = screen.getByRole('searchbox');
    await ui.type(search, 'example');
    expect(screen.getByText('server.host')).toBeInTheDocument();
    expect(screen.queryByText('admin.pass')).not.toBeInTheDocument();

    await ui.clear(search);
    await ui.type(search, '***');
    expect(screen.queryByText('admin.pass')).not.toBeInTheDocument();

    await ui.clear(search);
    await ui.type(search, 'PASS');
    expect(screen.getByText('admin.pass')).toBeInTheDocument();
  });
});
