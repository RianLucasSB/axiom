import { SkillMasteryBadge } from "@/components/mastery";
import { AddItem } from "./add-item";
import type { Skill } from "./curriculum-api";
import { ModuleNode } from "./module-node";
import styles from "./roadmap.module.css";

/** Começa fechada, para que todas as trilhas caibam em uma leitura rápida da página. */
export function SkillNode({ skill }: { skill: Skill }) {
  return (
    <details className={styles.skill}>
      <summary>
        <h4>{skill.title}</h4> <SkillMasteryBadge skill={skill.slug} />
      </summary>
      <div className={styles.children}>
        {skill.description && <p className={styles.muted}>{skill.description}</p>}
        {skill.modules.length === 0 && <p className={styles.muted}>Nenhum Module nesta Skill.</p>}
        {skill.modules.map((module, index) => (
          <ModuleNode
            key={module.id}
            module={module}
            position={index + 1}
            count={skill.modules.length}
          />
        ))}
        <AddItem kind="module" parentSlug={skill.slug} parentTitle={skill.title} />
      </div>
    </details>
  );
}
