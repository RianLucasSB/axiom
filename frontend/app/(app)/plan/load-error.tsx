type Props = { message: string; onRetry: () => void };

export function LoadError({ message, onRetry }: Props) {
  return (
    <>
      <p role="alert" className="form-error">
        {message}
      </p>
      <p>
        <button type="button" className="button" onClick={onRetry}>
          Tentar de novo
        </button>
      </p>
    </>
  );
}
