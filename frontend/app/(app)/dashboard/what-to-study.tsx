"use client";

import { useState } from "react";
import { NextTopicsCard } from "./next-topics-card";
import { TodayPlanCard } from "./today-plan-card";

/**
 * Os dois cards que respondem "o que estudar hoje". Concluir uma Task vinculada conclui a Activity,
 * que deixa de ser uma próxima atividade. Os outros cards não mudam com isso: o progresso por
 * trilha conta Topics concluídos, e as horas vêm das Study Sessions.
 */
export function WhatToStudy() {
  const [completions, setCompletions] = useState(0);
  return (
    <>
      <TodayPlanCard onActivityDone={() => setCompletions((current) => current + 1)} />
      <NextTopicsCard version={completions} />
    </>
  );
}
