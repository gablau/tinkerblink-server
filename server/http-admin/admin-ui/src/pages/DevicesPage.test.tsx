import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeApi } from '../test/fakeApi';
import { device } from '../test/fixtures';
import { DevicesPage } from './DevicesPage';

describe('DevicesPage', () => {
  it('filters the devices by text and by status', async () => {
    fakeApi({
      'GET /api/devices': [
        device({ owner: 'luca@example.com', id: 0, name: 'Boiler', online: true, lastLoggedIP: '192.168.1.20' }),
        device({ owner: 'anna@example.com', id: 1, name: 'Garden', projectName: 'Plants' }),
      ],
    });
    const ui = userEvent.setup();
    render(<DevicesPage />);

    expect(await screen.findByText('1 online of 2')).toBeInTheDocument();
    expect(screen.getByText('Garden')).toBeInTheDocument();

    const search = screen.getByRole('searchbox');
    await ui.type(search, '192.168.1');
    expect(screen.getByText('Boiler')).toBeInTheDocument();
    expect(screen.queryByText('Garden')).not.toBeInTheDocument();

    await ui.clear(search);
    await ui.type(search, 'PLANTS');
    expect(screen.getByText('Garden')).toBeInTheDocument();
    expect(screen.queryByText('Boiler')).not.toBeInTheDocument();

    await ui.click(screen.getByLabelText('Online only'));
    expect(screen.getByText('No devices.')).toBeInTheDocument();

    await ui.clear(search);
    expect(screen.getByText('Boiler')).toBeInTheDocument();
    expect(screen.queryByText('Garden')).not.toBeInTheDocument();
  });

  it('links each device to its owner', async () => {
    fakeApi({ 'GET /api/devices': [device({ owner: 'luca+home@example.com' })] });
    render(<DevicesPage />);

    expect(await screen.findByRole('link', { name: 'luca+home@example.com' }))
      .toHaveAttribute('href', '#/users/luca%2Bhome%40example.com');
  });
});
