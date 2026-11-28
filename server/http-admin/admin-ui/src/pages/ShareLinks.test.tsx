import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { fakeApi } from '../test/fakeApi';
import { project, shareLink } from '../test/fixtures';
import { ProjectShareLinks } from './ShareLinks';

const OWNER = 'luca@example.com';

describe('ProjectShareLinks', () => {
  it('shows only the links of the project, and the QR on request', async () => {
    fakeApi({});
    const links = [
      shareLink({ name: 'Mum', control: false, connected: 2 }),
      shareLink({ token: 'OtherProject1', dashId: 2, name: 'Other project' }),
    ];
    const ui = userEvent.setup();
    render(<ProjectShareLinks owner={OWNER} project={project({ id: 1 })} all={links} onChanged={vi.fn()} />);

    expect(screen.getByText('Mum')).toBeInTheDocument();
    expect(screen.queryByText('Other project')).not.toBeInTheDocument();
    expect(screen.getByText('view only')).toBeInTheDocument();
    expect(screen.getByText(/2 apps connected now/)).toBeInTheDocument();
    expect(screen.queryByRole('img')).not.toBeInTheDocument();

    await ui.click(screen.getByRole('button', { name: 'Show QR' }));
    expect(screen.getByRole('img', { name: 'QR code of the link "Mum"' }))
      .toHaveAttribute('src', '/admin/api/sharelinks/ShareToken01/qr');

    await ui.click(screen.getByRole('button', { name: 'Hide QR' }));
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
  });

  it('creates a link for the project', async () => {
    const server = fakeApi({ 'POST /api/sharelinks': shareLink({ token: 'NewLink00001', name: 'Garden phone' }) });
    const onChanged = vi.fn();
    const ui = userEvent.setup();
    render(<ProjectShareLinks owner={OWNER} project={project({ id: 1 })} all={[]} onChanged={onChanged} />);

    expect(screen.getByText('Share links: none')).toBeInTheDocument();
    await ui.click(screen.getByRole('button', { name: 'New link…' }));
    await ui.type(screen.getByLabelText('Who the link is for'), 'Garden phone');
    await ui.click(screen.getByLabelText(/^Control/));
    await ui.click(screen.getByRole('button', { name: 'Create link and QR code' }));

    await waitFor(() => expect(onChanged).toHaveBeenCalled());
    expect(server.find('POST', '/sharelinks')[0].body)
      .toEqual({ owner: OWNER, dashId: 1, name: 'Garden phone', control: false });
  });

  it('revokes a link only after the confirmation', async () => {
    const server = fakeApi({ 'DELETE /api/sharelinks/ShareToken01': {} });
    vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true);
    const onChanged = vi.fn();
    const ui = userEvent.setup();
    render(<ProjectShareLinks owner={OWNER} project={project({ id: 1 })} all={[shareLink({})]} onChanged={onChanged} />);

    await ui.click(screen.getByRole('button', { name: 'Revoke' }));
    expect(server.calls).toHaveLength(0);

    await ui.click(screen.getByRole('button', { name: 'Revoke' }));
    await waitFor(() => expect(onChanged).toHaveBeenCalled());
    expect(server.find('DELETE', '/sharelinks/ShareToken01')).toHaveLength(1);
  });
});
