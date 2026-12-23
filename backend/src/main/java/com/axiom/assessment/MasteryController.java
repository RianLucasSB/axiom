package com.axiom.assessment;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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

    /**
     * What recording these answers would result in, by the rule the projection uses. The latest Diagnostic decides, so
     * the user's existing Evidence does not matter. Writes nothing.
     */
    @PostMapping("/api/diagnostic/preview")
    ResponseEntity<Object> previewDiagnostic(@RequestBody DiagnosticAnswers body) {
        if (body.answers() == null || body.answers().isEmpty()) {
            return error(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        List<MasteryPreview> previews = new ArrayList<>();
        for (Map.Entry<String, String> entry : body.answers().entrySet()) {
            Optional<DiagnosticAnswer> answer = DiagnosticAnswer.fromApiName(entry.getValue());
            if (answer.isEmpty()) {
                return error(HttpStatus.BAD_REQUEST, "invalid_request");
            }
            previews.add(new MasteryPreview(entry.getKey(), MasteryRules.fromDiagnostic(answer.get())));
        }
        if (!skills.findAllSlugs().containsAll(body.answers().keySet())) {
            return error(HttpStatus.BAD_REQUEST, "invalid_skill");
        }
        return ResponseEntity.ok(previews);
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
