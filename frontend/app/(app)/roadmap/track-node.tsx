import { AddItem } from "./add-item";
import type { LearningTrack } from "./curriculum-api";
import styles from "./roadmap.module.css";
import { SkillNode } from "./skill-node";

/**
 * Os níveis usam `<details>`: o estado aberto/fechado fica no DOM, e o Next o preserva
 * quando o usuário abre um Topic e volta. `open` é só o estado inicial.
 */
export function TrackNode({ track }: { track: LearningTrack }) {
  return (
    <details open className={styles.track}>
      <summary>
        <h3>{track.title}</h3>
      </summary>
      <div className={styles.children}>
        {track.skills.length === 0 && <p className={styles.muted}>Nenhuma Skill nesta trilha.</p>}
        {track.skills.map((skill) => (
          <SkillNode key={skill.id} skill={skill} />
        ))}
        <AddItem kind="skill" parentSlug={track.slug} parentTitle={track.title} />
      </div>
    </details>
  );
}
