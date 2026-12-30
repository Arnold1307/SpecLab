// Workflow-Engine-Entities werden in späteren Tasks von anderen Modulen (z.B. release, feature)
// referenziert. Daher wird dieses Package explizit als Named Interface freigegeben.
@org.springframework.modulith.NamedInterface("domain")
package de.acme.speclab.workflow.domain;
