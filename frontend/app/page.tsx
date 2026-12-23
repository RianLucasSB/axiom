import { redirect } from "next/navigation";

/** O Dashboard é o ponto de entrada; o login (local e Google) termina aqui. */
export default function Home() {
  redirect("/dashboard");
}
