import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { fakeApi } from '../test/fakeApi';
import { assignment, project, user } from '../test/fixtures';
import { AssignedToUser, ProjectViewers } from './Assignments';

const ANNA = 'anna@example.com';
const LUCA = 'luca@example.com';

describe('AssignedToUser', () => {
  it('assigns a project not assigned yet, choosing the owner first', async () => {
    const server = fakeApi({
      'GET /api/users/luca%40example.com/projects': [
        project({ id: 1, name: 'Home' }),
        project({ id: 2, name: 'Garden' }),
      ],
      'POST /api/assignments': assignment({ dashId: 2 }),
    });
    const onChanged = vi.fn();
    const ui = userEvent.setup();
    render(
      <AssignedToUser email={ANNA} onChanged={onChanged}
                      all={[assignment({ viewer: ANNA, owner: LUCA, dashId: 1 })]}
                      users={[user({ email: ANNA, projects: 1 }), user({ email: LUCA, projects: 2 }),
                        user({ email: 'empty@example.com', projects: 0 })]} />,
    );

    const owner = screen.getByLabelText('Owner');
    // the user and those without projects are not offered as owners
    expect(Array.from((owner as HTMLSelectElement).options).map((o) => o.value)).toEqual(['', LUCA]);
    expect(screen.getByRole('button', { name: 'Assign' })).toBeDisabled();

    await ui.selectOptions(owner, LUCA);
    const projectSelect = screen.getByLabelText('Project') as HTMLSelectElement;
    await waitFor(() => expect(projectSelect).toBeEnabled());
    // Home is already assigned to Anna
    expect(Array.from(projectSelect.options).map((o) => o.text)).toEqual(['Choose…', 'Garden']);

    await ui.selectOptions(projectSelect, '2');
    await ui.click(screen.getByRole('button', { name: 'Assign' }));

    await waitFor(() => expect(onChanged).toHaveBeenCalled());
    expect(server.find('POST', '/assignments')[0].body).toEqual({ viewer: ANNA, owner: LUCA, dashId: 2, control: false });
  });

  it('switches the access and revokes an assignment', async () => {
    const server = fakeApi({
      'POST /api/assignments': assignment({ control: false }),
      'DELETE /api/assignments/anna%40example.com/luca%40example.com/1': {},
    });
    const onChanged = vi.fn();
    const ui = userEvent.setup();
    render(<AssignedToUser email={ANNA} onChanged={onChanged} users={[]}
                           all={[assignment({ viewer: ANNA, owner: LUCA, dashId: 1, control: true, active: false })]} />);

    expect(screen.getByText(/Not visible: project deleted/)).toBeInTheDocument();
    expect(screen.getByText('No other users with projects to assign.')).toBeInTheDocument();

    await ui.click(screen.getByRole('button', { name: 'View only' }));
    await waitFor(() => expect(onChanged).toHaveBeenCalledTimes(1));
    expect(server.find('POST', '/assignments')[0].body).toEqual({ viewer: ANNA, owner: LUCA, dashId: 1, control: false });

    await ui.click(screen.getByRole('button', { name: 'Revoke' }));
    await waitFor(() => expect(onChanged).toHaveBeenCalledTimes(2));
    expect(server.find('DELETE', '/assignments/anna%40example.com/luca%40example.com/1')).toHaveLength(1);
  });
});

describe('ProjectViewers', () => {
  it('revokes the access of a viewer only after the confirmation', async () => {
    const server = fakeApi({ 'DELETE /api/assignments/anna%40example.com/luca%40example.com/1': {} });
    const confirm = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true);
    const onChanged = vi.fn();
    const ui = userEvent.setup();
    render(<ProjectViewers owner={LUCA} project={project({ id: 1 })} onChanged={onChanged}
                           all={[assignment({ viewer: ANNA }), assignment({ viewer: 'other@example.com', dashId: 2 })]} />);

    expect(screen.getByRole('link', { name: ANNA })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'other@example.com' })).not.toBeInTheDocument();

    await ui.click(screen.getByRole('button', { name: 'revoke' }));
    expect(confirm).toHaveBeenCalledWith(`Revoke the access of ${ANNA} to "Home"?`);
    expect(server.calls).toHaveLength(0);

    await ui.click(screen.getByRole('button', { name: 'revoke' }));
    await waitFor(() => expect(onChanged).toHaveBeenCalled());
    expect(server.calls).toHaveLength(1);
  });
});
