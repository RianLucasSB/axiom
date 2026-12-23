import { useState } from "react";
import { Goals } from "../goals/goals";
import styles from "../goals/goals.module.css";

type Props = { onBack: () => void; onNext: () => void };

/** Passo 2: ao menos um Goal, com o Career Track dele. Usa a mesma lista de /goals. */
export function GoalsStep({ onBack, onNext }: Props) {
  /** null até a lista carregar: ainda não se sabe se falta um Goal. */
  const [count, setCount] = useState<number | null>(null);
  const [attempted, setAttempted] = useState(false);

  function handleNext() {
    setAttempted(count === 0);
    if (count) onNext();
  }

  return (
    <div className={styles.goals}>
      <div>
        <h1>Seus Goals</h1>
        <p>Cadastre ao menos um Goal e escolha o Career Track que leva até ele.</p>
      </div>
      <Goals onCountChange={setCount} />
      {attempted && count === 0 && (
        <p role="alert" className="form-error">
          Crie ao menos um Goal para continuar.
        </p>
      )}
      <div className={styles.actions}>
        <button type="button" className="button" onClick={onBack}>
          Voltar
        </button>
        <button
          type="button"
          className="button"
          disabled={count === null}
          onClick={handleNext}
        >
          Continuar
        </button>
      </div>
    </div>
  );
}
