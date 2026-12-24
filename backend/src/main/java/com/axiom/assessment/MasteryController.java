package com.axiom.assessment;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Records Evidence, and reads or previews the resulting Mastery State. No endpoint accepts a state (ADR-0003). */
@RestController
class MasteryController {

    private final SkillCatalog skills;
    private final MasteryProjection mastery;

    MasteryController(SkillCatalog skills, MasteryProjection mastery) {
        this.skills = skills;
        this.mastery = mastery;
    }

    @GetMapping("/api/skills/mastery")
    List<Mastery> list() {
        return mastery.findAll();
    }

    /** Always adds a new Evidence, even for a repeated answer: the history is never rewritten. */
    @PostMapping("/api/skills/{slug}/diagnostic")
    ResponseEntity<Object> recordDiagnostic(@PathVariable String slug, @RequestBody DiagnosticRequest body) {
        Optional<DiagnosticAnswer> answer = DiagnosticAnswer.fromApiName(body.answer());
        if (answer.isEmpty()) {
            return error(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        Optional<Long> skillId = skills.findIdBySlug(slug);
        if (skillId.isEmpty()) {
            return error(HttpStatus.NOT_FOUND, "not_found");
        }
        mastery.recordDiagnostic(skillId.get(), answer.get());
        return ResponseEntity.status(HttpStatus.CREATED).body(mastery.find(skillId.get()));
    }

    /** The user's latest answers, in the format the confirmation accepts, to redo the Diagnostic from them. */
    @GetMapping("/api/diagnostic")
    DiagnosticAnswers latestDiagnostic() {
        return new DiagnosticAnswers(mastery.findLatestDiagnosticAnswers().stream()
                .collect(Collectors.toMap(SkillAnswer::skill, answer -> answer.answer().apiName())));
    }

    /**
     * What recording these answers would result in, by the rule the projection uses. The latest Diagnostic decides, so
     * the user's existing Evidence does not matter. Writes nothing.
     */
    @PostMapping("/api/diagnostic/preview")
    ResponseEntity<Object> previewDiagnostic(@RequestBody DiagnosticAnswers body) {
        return withValidAnswers(body, answers -> answers.stream()
                .map(answer -> new MasteryPreview(answer.skill(), MasteryRules.fromDiagnostic(answer.answer())))
                .toList());
    }

    /**
     * Confirms the Diagnostic: all the answers are recorded, or none. Safe to repeat, because only an answer that
     * differs from the user's latest one for that Skill is recorded. Responds with the resulting Mastery of the answered
     * Skills, in the order of the curriculum.
     */
    @PostMapping("/api/diagnostic")
    ResponseEntity<Object> confirmDiagnostic(@RequestBody DiagnosticAnswers body) {
        return withValidAnswers(body, answers -> {
            mastery.confirmDiagnostic(answers);
            return mastery.findAll().stream().filter(found -> body.answers().containsKey(found.skill())).toList();
        });
    }

    private ResponseEntity<Object> withValidAnswers(DiagnosticAnswers body,
            Function<List<SkillAnswer>, Object> action) {
        if (body.answers() == null || body.answers().isEmpty()
                || body.answers().values().stream().anyMatch(answer -> DiagnosticAnswer.fromApiName(answer).isEmpty())) {
            return error(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        Map<String, Long> ids = skills.findIdsBySlug();
        if (!ids.keySet().containsAll(body.answers().keySet())) {
            return error(HttpStatus.BAD_REQUEST, "invalid_skill");
        }
        return ResponseEntity.ok(action.apply(body.answers().entrySet().stream()
                .map(entry -> new SkillAnswer(ids.get(entry.getKey()), entry.getKey(),
                        DiagnosticAnswer.fromApiName(entry.getValue()).orElseThrow()))
                .toList()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Object> unreadableBody() {
        return error(HttpStatus.BAD_REQUEST, "invalid_request");
    }

    private static ResponseEntity<Object> error(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    /** A String, not the enum, because Jackson would also accept an ordinal such as {@code 2}. */
    record DiagnosticRequest(String answer) {
    }

    /** Answers by Skill slug, so a Skill cannot come twice. */
    record DiagnosticAnswers(Map<String, String> answers) {
    }
}
