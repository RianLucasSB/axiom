import { SkillMasteryBadge } from "@/components/mastery";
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
        <p className={styles.muted}>{skill.description}</p>
        {skill.modules.length === 0 && <p className={styles.muted}>Nenhum Module nesta Skill.</p>}
        {skill.modules.map((module) => (
          <ModuleNode key={module.id} module={module} />
        ))}
      </div>
    </details>
  );
}
