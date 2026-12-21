import { ApiError, apiDetail } from '@/api/problem';
import { useEffect, useState, type FormEvent } from 'react';
import { FolderKanban, Plus, Users, Shield, Trash2, ArrowLeft } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { useProject } from '@/app/projectContext';
import {
  listProjects,
  createProject,
  getProject,
  getProjectMembers,
  addProjectMemberByContact,
  removeProjectMember,
  getProjectMappings,
  addOrUpdateProjectMapping,
  removeProjectMapping,
} from '@/api/projectApi';
import type {
  ProjectView,
  ProjectMembershipView,
  ProjectGroupMappingView,
  ProjectRole,
} from '@/api/types';
import { ErrorNote } from '@/shared/ErrorNote';
import { usePersona } from '@/app/personaContext';


export default function ProjectsPage() {
  const { refreshProjects } = useProject();
  const { admin: orgAdmin } = usePersona();
  const [projects, setProjects] = useState<ProjectView[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Create project modal state
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [key, setKey] = useState('');
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [workflowTemplate, setWorkflowTemplate] = useState('standard-approval');

  // Selected project for member/group management
  const [selectedProject, setSelectedProject] = useState<ProjectView | null>(null);
  const [members, setMembers] = useState<ProjectMembershipView[]>([]);
  const [mappings, setMappings] = useState<ProjectGroupMappingView[]>([]);
  const [myRoles, setMyRoles] = useState<ProjectRole[]>([]);
  const [loadingDetails, setLoadingDetails] = useState(false);
  const [detailsError, setDetailsError] = useState<string | null>(null);

  // Add member modal/state
  const [newMemberName, setNewMemberName] = useState('');
  const [newMemberEmail, setNewMemberEmail] = useState('');
  const [newMemberRoles, setNewMemberRoles] = useState<ProjectRole[]>(['DEV']);

  // Add mapping state
  const [newIdpGroup, setNewIdpGroup] = useState('');
  const [newMappingRoles, setNewMappingRoles] = useState<ProjectRole[]>(['DEV']);

  async function load() {
    setLoading(true);
    setError(null);
    try {
      const data = await listProjects();
      setProjects(data);
    } catch (err) {
      setError(apiDetail(err) || 'Fehler beim Laden der Projekte');
    } finally {
      setLoading(false);
    }
  }

  // The first load runs in promise callbacks: the effect body itself sets no state.
  useEffect(() => {
    let active = true;
    listProjects()
      .then((data) => { if (active) setProjects(data); })
      .catch((err) => { if (active) setError(apiDetail(err) || 'Fehler beim Laden der Projekte'); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, []);

  async function handleSelectProject(project: ProjectView) {
    setSelectedProject(project);
    setDetailsError(null);
    setMembers([]);
    setMappings([]);
    setLoadingDetails(true);
    try {
      // Eigene Rollen im Projekt stehen nur in der Detailansicht. Mappings sind nur für Administratoren lesbar.
      const detail = await getProject(project.id);
      const roles = detail.myRoles ?? [];
      setMyRoles(roles);
      const mayAdminister = !!orgAdmin || roles.includes('PROJECT_ADMIN');
      const [membersResult, mappingsResult] = await Promise.allSettled([
        getProjectMembers(project.id),
        mayAdminister ? getProjectMappings(project.id) : Promise.resolve([] as ProjectGroupMappingView[]),
      ]);
      if (membersResult.status === 'fulfilled') setMembers(membersResult.value);
      if (mappingsResult.status === 'fulfilled') setMappings(mappingsResult.value);
      const failure = membersResult.status === 'rejected' ? membersResult.reason
        : mappingsResult.status === 'rejected' ? mappingsResult.reason : null;
      if (failure) setDetailsError(apiDetail(failure) || 'Fehler beim Laden der Projektdetails');
    } catch (err) {
      setDetailsError(apiDetail(err) || 'Fehler beim Laden der Projektdetails');
    } finally {
      setLoadingDetails(false);
    }
  }

  async function handleCreateProject(e: FormEvent) {
    e.preventDefault();
    setError(null);
    try {
      await createProject({
        key: key.trim().toUpperCase(),
        name: name.trim(),
        description: description.trim() || undefined,
        defaultWorkflowTemplate: workflowTemplate,
      });
      setShowCreateModal(false);
      setKey('');
      setName('');
      setDescription('');
      await load();
      await refreshProjects();
    } catch (err) {
      setError(apiDetail(err) || 'Fehler beim Erstellen des Projekts');
    }
  }

  async function handleAddMember(e: FormEvent) {
    e.preventDefault();
    if (!selectedProject || !newMemberName.trim() || !newMemberEmail.trim()) return;
    try {
      await addProjectMemberByContact(selectedProject.id, {
        name: newMemberName.trim(),
        email: newMemberEmail.trim(),
        roles: newMemberRoles,
      });
      setNewMemberName('');
      setNewMemberEmail('');
      const updated = await getProjectMembers(selectedProject.id);
      setMembers(updated);
    } catch (err) {
      setError(apiDetail(err) || 'Fehler beim Hinzufügen des Mitglieds');
    }
  }

  async function handleRemoveMember(personaId: string) {
    if (!selectedProject) return;
    try {
      await removeProjectMember(selectedProject.id, personaId);
      const updated = await getProjectMembers(selectedProject.id);
      setMembers(updated);
    } catch (err) {
      setError(apiDetail(err) || 'Fehler beim Entfernen des Mitglieds');
    }
  }

  async function handleAddMapping(e: FormEvent) {
    e.preventDefault();
    if (!selectedProject || !newIdpGroup.trim()) return;
    try {
      await addOrUpdateProjectMapping(
        selectedProject.id,
        newIdpGroup.trim(),
        newMappingRoles,
      );
      setNewIdpGroup('');
      const updated = await getProjectMappings(selectedProject.id);
      setMappings(updated);
    } catch (err) {
      setError(apiDetail(err) || 'Fehler beim Hinzufügen des IdP-Mappings');
    }
  }

  async function handleRemoveMapping(idpGroup: string) {
    if (!selectedProject) return;
    try {
      await removeProjectMapping(selectedProject.id, idpGroup);
      const updated = await getProjectMappings(selectedProject.id);
      setMappings(updated);
    } catch (err) {
      setError(apiDetail(err) || 'Fehler beim Entfernen des Mappings');
    }
  }

  function toggleRole(role: ProjectRole, current: ProjectRole[], setter: (r: ProjectRole[]) => void) {
    setter(
      current.includes(role)
        ? current.filter((r) => r !== role)
        : [...current, role],
    );
  }

  const canAdminister = !!orgAdmin || myRoles.includes('PROJECT_ADMIN');

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      {selectedProject ? (
        <div className="space-y-6">
          <div className="flex items-center gap-3">
            <Button variant="ghost" size="sm" onClick={() => setSelectedProject(null)}>
              <ArrowLeft className="size-4 mr-1" /> Zurück zu allen Projekten
            </Button>
          </div>

          <div className="flex items-center justify-between border-b pb-4">
            <div>
              <div className="flex items-center gap-2">
                <span className="rounded bg-primary/10 px-2 py-0.5 font-mono text-sm font-bold text-primary">
                  {selectedProject.key}
                </span>
                <h1 className="text-2xl font-bold">{selectedProject.name}</h1>
              </div>
              {selectedProject.description && (
                <p className="mt-1 text-sm text-muted-foreground">
                  {selectedProject.description}
                </p>
              )}
            </div>
          </div>

          {error && (
            <Alert variant="destructive">
              <AlertTitle>Fehler</AlertTitle>
              <AlertDescription className="flex items-center gap-3">
                {error}
                <Button size="sm" variant="outline" onClick={() => void load()}>Erneut versuchen</Button>
              </AlertDescription>
            </Alert>
          )}

          {loadingDetails ? (
            <div className="py-8 text-center text-sm text-muted-foreground">
              Lade Mitglieder und Rollen …
            </div>
          ) : (
            <>
            {detailsError && (
              <ErrorNote
                error={new ApiError(0, 'Fehler beim Laden der Projektdetails', detailsError)}
                onRetry={() => void handleSelectProject(selectedProject)}
              />
            )}
            <div className="grid gap-6 md:grid-cols-2">
              {/* Projekt-Mitglieder */}
              <div className="rounded-lg border border-border bg-card p-5 space-y-4">
                <div className="flex items-center gap-2 font-semibold">
                  <Users className="size-5 text-primary" />
                  <h2>Projekt-Mitglieder</h2>
                </div>

                {canAdminister && (
                <form onSubmit={handleAddMember} className="space-y-2 rounded border bg-muted/30 p-3">
                  <div className="text-xs font-semibold uppercase text-muted-foreground">
                    Mitglied hinzufügen
                  </div>
                  <div className="grid gap-2 sm:grid-cols-2">
                    <Input
                      placeholder="Name (z. B. Max Mustermann)"
                      value={newMemberName}
                      onChange={(e) => setNewMemberName(e.target.value)}
                      required
                      className="text-sm"
                    />
                    <Input
                      type="email"
                      placeholder="E-Mail"
                      value={newMemberEmail}
                      onChange={(e) => setNewMemberEmail(e.target.value)}
                      required
                      className="text-sm"
                    />
                  </div>
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-3 text-xs">
                      {(['DEV', 'PO', 'PROJECT_ADMIN'] as ProjectRole[]).map((r) => (
                        <label key={r} className="flex items-center gap-1 cursor-pointer">
                          <input
                            type="checkbox"
                            checked={newMemberRoles.includes(r)}
                            onChange={() => toggleRole(r, newMemberRoles, setNewMemberRoles)}
                          />
                          <span>{r}</span>
                        </label>
                      ))}
                    </div>
                    <Button
                      type="submit"
                      size="sm"
                      disabled={!newMemberName.trim() || !newMemberEmail.trim() || newMemberRoles.length === 0}
                    >
                      Hinzufügen
                    </Button>
                  </div>
                  <div className="flex items-center gap-3 text-xs pt-1">
                    {(['DEV', 'PO', 'BA', 'RE', 'QA', 'VIEWER', 'PROJECT_ADMIN'] as ProjectRole[]).map((r) => (
                      <label key={r} className="flex items-center gap-1 cursor-pointer">
                        <input
                          type="checkbox"
                          checked={newMemberRoles.includes(r)}
                          onChange={() => toggleRole(r, newMemberRoles, setNewMemberRoles)}
                        />
                        <span>{r}</span>
                      </label>
                    ))}
                  </div>
                </form>
                )}

                <div className="divide-y divide-border rounded border">
                  {members.length === 0 ? (
                    <div className="p-4 text-center text-xs text-muted-foreground">
                      Keine expliziten Mitglieder zugewiesen.
                    </div>
                  ) : (
                    members.map((m) => (
                      <div
                        key={m.personaId}
                        className="flex items-center justify-between p-3 text-sm hover:bg-muted/30"
                      >
                        <div>
                          <div className="font-medium">{m.personaName ?? m.personaId}</div>
                          {m.email && <div className="text-xs text-muted-foreground">{m.email}</div>}
                          <div className="flex gap-1 mt-1">
                            {m.roles.map((r) => (
                              <span
                                key={r}
                                className="rounded bg-secondary px-1.5 py-0.5 text-xs text-secondary-foreground"
                              >
                                {r}
                              </span>
                            ))}
                            <span className="text-xs text-muted-foreground ml-1">
                              ({m.source})
                            </span>
                          </div>
                        </div>
                        {canAdminister && (
                        <Button
                          aria-label={`Mitglied ${m.personaId} entfernen`}
                          variant="ghost"
                          size="sm"
                          className="text-destructive hover:bg-destructive/10"
                          onClick={() => handleRemoveMember(m.personaId)}
                        >
                          <Trash2 className="size-4" />
                        </Button>
                        )}
                      </div>
                    ))
                  )}
                </div>
              </div>

              {/* IdP-Gruppen-Mappings */}
              <div className="rounded-lg border border-border bg-card p-5 space-y-4">
                <div className="flex items-center gap-2 font-semibold">
                  <Shield className="size-5 text-primary" />
                  <h2>SSO / IdP Gruppen-Mappings</h2>
                </div>

                {canAdminister && (
                <form onSubmit={handleAddMapping} className="space-y-2 rounded border bg-muted/30 p-3">
                  <div className="text-xs font-semibold uppercase text-muted-foreground">
                    IdP-Gruppe zuweisen
                  </div>
                  <div className="flex gap-2">
                    <Input
                      placeholder="IdP-Gruppenname (z. B. speclab-devs)"
                      value={newIdpGroup}
                      onChange={(e) => setNewIdpGroup(e.target.value)}
                      required
                      className="text-sm"
                    />
                    <Button type="submit" size="sm" disabled={!newIdpGroup.trim() || newMappingRoles.length === 0}>
                      Zuweisen
                    </Button>
                  </div>
                  <div className="flex items-center gap-3 text-xs pt-1">
                    {(['DEV', 'PO', 'BA', 'RE', 'QA', 'VIEWER', 'PROJECT_ADMIN'] as ProjectRole[]).map((r) => (
                      <label key={r} className="flex items-center gap-1 cursor-pointer">
                        <input
                          type="checkbox"
                          checked={newMappingRoles.includes(r)}
                          onChange={() => toggleRole(r, newMappingRoles, setNewMappingRoles)}
                        />
                        <span>{r}</span>
                      </label>
                    ))}
                  </div>
                </form>
                )}

                <div className="divide-y divide-border rounded border">
                  {!canAdminister ? (
                    <div className="p-4 text-center text-xs text-muted-foreground">
                      Nur Projektadministratoren sehen und ändern die IdP-Gruppen-Zuordnung.
                    </div>
                  ) : mappings.length === 0 ? (
                    <div className="p-4 text-center text-xs text-muted-foreground">
                      Keine Gruppen-Mappings konfiguriert.
                    </div>
                  ) : (
                    mappings.map((g) => (
                      <div
                        key={g.idpGroup}
                        className="flex items-center justify-between p-3 text-sm hover:bg-muted/30"
                      >
                        <div>
                          <div className="font-mono text-xs font-semibold">{g.idpGroup}</div>
                          <div className="flex gap-1 mt-1">
                            {g.roles.map((r) => (
                              <span
                                key={r}
                                className="rounded bg-secondary px-1.5 py-0.5 text-xs text-secondary-foreground"
                              >
                                {r}
                              </span>
                            ))}
                          </div>
                        </div>
                        {canAdminister && (
                        <Button
                          aria-label={`Mapping ${g.idpGroup} entfernen`}
                          variant="ghost"
                          size="sm"
                          className="text-destructive hover:bg-destructive/10"
                          onClick={() => handleRemoveMapping(g.idpGroup)}
                        >
                          <Trash2 className="size-4" />
                        </Button>
                        )}
                      </div>
                    ))
                  )}
                </div>
              </div>
            </div>
            </>
          )}
        </div>
      ) : (
        <div className="space-y-6">
          <div className="flex items-center justify-between">
            <div>
              <h1 className="text-2xl font-bold tracking-tight">Projekte</h1>
              <p className="text-sm text-muted-foreground">
                Projekte, Projektrollen und SSO-Gruppen-Mappings verwalten.
              </p>
            </div>
            <Button onClick={() => setShowCreateModal(true)}>
              <Plus className="mr-2 size-4" /> Neues Projekt
            </Button>
          </div>

          {error && (
            <Alert variant="destructive">
              <AlertTitle>Fehler</AlertTitle>
              <AlertDescription className="flex items-center gap-3">
                {error}
                <Button size="sm" variant="outline" onClick={() => void load()}>Erneut versuchen</Button>
              </AlertDescription>
            </Alert>
          )}

          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {loading ? (
              <div className="col-span-full py-12 text-center text-sm text-muted-foreground">
                Lade Projekte …
              </div>
            ) : projects.length === 0 ? (
              <div className="col-span-full py-12 text-center text-sm text-muted-foreground">
                Keine Projekte vorhanden.
              </div>
            ) : (
              projects.map((p) => (
                <div
                  key={p.id}
                  onClick={() => handleSelectProject(p)}
                  className="flex flex-col justify-between rounded-lg border border-border bg-card p-5 shadow-sm transition-all hover:border-primary/50 hover:shadow-md cursor-pointer"
                >
                  <div>
                    <div className="flex items-center justify-between">
                      <span className="rounded bg-primary/10 px-2 py-0.5 font-mono text-xs font-bold text-primary">
                        {p.key}
                      </span>
                      <FolderKanban className="size-4 text-muted-foreground" />
                    </div>
                    <h2 className="mt-3 text-lg font-semibold text-foreground">{p.name}</h2>
                    <p className="mt-1 text-sm text-muted-foreground line-clamp-2">
                      {p.description || 'Keine Beschreibung.'}
                    </p>
                  </div>
                  <div className="mt-4 flex items-center justify-between border-t border-border pt-3 text-xs text-muted-foreground">
                    <span>Workflow: {p.defaultWorkflowTemplate}</span>
                    <span className="text-primary hover:underline">Verwalten →</span>
                  </div>
                </div>
              ))
            )}
          </div>

          {showCreateModal && (
            <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
              <div className="w-full max-w-md rounded-lg border border-border bg-card p-6 shadow-xl">
                <h2 className="text-lg font-semibold">Neues Projekt anlegen</h2>
                <form onSubmit={handleCreateProject} className="mt-4 space-y-4">
                  <div className="space-y-1.5">
                    <Label htmlFor="proj-key">Projekt-Schlüssel (Key)</Label>
                    <Input
                      id="proj-key"
                      placeholder="z. B. CORE oder PROJ"
                      required
                      value={key}
                      onChange={(e) => setKey(e.target.value.toUpperCase())}
                    />
                  </div>
                  <div className="space-y-1.5">
                    <Label htmlFor="proj-name">Projektname</Label>
                    <Input
                      id="proj-name"
                      placeholder="z. B. Core Platform"
                      required
                      value={name}
                      onChange={(e) => setName(e.target.value)}
                    />
                  </div>
                  <div className="space-y-1.5">
                    <Label htmlFor="proj-desc">Beschreibung</Label>
                    <Input
                      id="proj-desc"
                      placeholder="Kurze Beschreibung des Projekts"
                      value={description}
                      onChange={(e) => setDescription(e.target.value)}
                    />
                  </div>
                  <div className="space-y-1.5">
                    <Label htmlFor="proj-wf">Standard-Workflow-Vorlage</Label>
                    <select
                      id="proj-wf"
                      value={workflowTemplate}
                      onChange={(e) => setWorkflowTemplate(e.target.value)}
                      className="w-full rounded-md border border-input bg-background p-2 text-sm"
                    >
                      <option value="standard-approval">Standard Approval</option>
                      <option value="four-eyes">Vier-Augen-Prinzip (PO + DEV)</option>
                    </select>
                  </div>
                  <div className="flex justify-end gap-2 pt-2">
                    <Button
                      type="button"
                      variant="outline"
                      onClick={() => setShowCreateModal(false)}
                    >
                      Abbrechen
                    </Button>
                    <Button type="submit" disabled={!key.trim() || !name.trim()}>
                      Projekt erstellen
                    </Button>
                  </div>
                </form>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
