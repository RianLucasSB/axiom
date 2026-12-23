package com.axiom.curriculum;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.axiom.curriculum.TrackDefinition.ModuleEntry;
import com.axiom.curriculum.TrackDefinition.ResourceEntry;
import com.axiom.curriculum.TrackDefinition.SkillEntry;
import com.axiom.curriculum.TrackDefinition.TopicEntry;
import com.axiom.userdata.SharedData;

/**
 * Brings the curriculum tables in line with the YAMLs. Rows keep their ids, because user data points to them, and
 * nothing is ever deleted: rows that left the YAMLs are only reported.
 */
@Service
@SharedData("the curriculum is the same for every user")
class CurriculumImporter {

    private final LearningTrackRepository tracks;
    private final SkillRepository skills;
    private final ModuleRepository modules;
    private final TopicRepository topics;
    private final TopicPrerequisiteRepository prerequisites;
    private final LearningObjectiveRepository objectives;
    private final LearningResourceRepository resources;

    CurriculumImporter(LearningTrackRepository tracks, SkillRepository skills, ModuleRepository modules,
            TopicRepository topics, TopicPrerequisiteRepository prerequisites, LearningObjectiveRepository objectives,
            LearningResourceRepository resources) {
        this.tracks = tracks;
        this.skills = skills;
        this.modules = modules;
        this.topics = topics;
        this.prerequisites = prerequisites;
        this.objectives = objectives;
        this.resources = resources;
    }

    @Transactional
    ImportReport importAll(List<TrackDefinition> definitions) {
        Level<LearningTrack> trackLevel = new Level<>("learning_tracks", tracks::findAll, tracks::save, LearningTrack::slug);
        Level<Skill> skillLevel = new Level<>("skills", skills::findAll, skills::save, Skill::slug);
        Level<Module> moduleLevel = new Level<>("modules", modules::findAll, modules::save, Module::slug);
        Level<Topic> topicLevel = new Level<>("topics", topics::findAll, topics::save, Topic::slug);
        Map<String, Long> topicIds = new HashMap<>();

        int trackOrder = 0;
        for (TrackDefinition definition : definitions) {
            var file = definition.file();
            LearningTrack existingTrack = trackLevel.existing(file.slug());
            long trackId = trackLevel.save(existingTrack, new LearningTrack(
                    existingTrack == null ? null : existingTrack.id(),
                    file.slug(), file.title(), file.kind(), ++trackOrder)).id();
            Map<String, TopicEntry> entries = definition.topics().stream()
                    .collect(Collectors.toMap(TopicEntry::id, Function.identity()));

            int skillOrder = 0;
            for (SkillEntry skill : file.skills()) {
                Skill existingSkill = skillLevel.existing(skill.slug());
                long skillId = skillLevel.save(existingSkill, new Skill(
                        existingSkill == null ? null : existingSkill.id(),
                        trackId, skill.slug(), skill.title(), skill.description(), ++skillOrder)).id();

                int moduleOrder = 0;
                for (ModuleEntry module : skill.modules()) {
                    Module existingModule = moduleLevel.existing(module.slug());
                    long moduleId = moduleLevel.save(existingModule, new Module(
                            existingModule == null ? null : existingModule.id(),
                            skillId, module.slug(), module.title(), ++moduleOrder)).id();

                    int topicOrder = 0;
                    for (String slug : module.topics()) {
                        TopicEntry entry = entries.get(slug);
                        Topic existingTopic = topicLevel.existing(slug);
                        topicIds.put(slug, topicLevel.save(existingTopic, new Topic(
                                existingTopic == null ? null : existingTopic.id(),
                                moduleId, slug, entry.title(), entry.difficulty(), entry.estimatedHours(),
                                ++topicOrder)).id());
                    }
                }
            }
        }

        Map<Long, String> slugs = topics.findAll().stream().collect(Collectors.toMap(Topic::id, Topic::slug));
        Level<LearningObjective> objectiveLevel = new Level<>("learning_objectives", objectives::findAll, objectives::save,
                objective -> slugs.get(objective.topicId()) + ": " + objective.description());
        Level<LearningResource> resourceLevel = new Level<>("learning_resources", resources::findAll, resources::save,
                resource -> slugs.get(resource.topicId()) + ": " + resource.title());
        List<TopicEntry> allTopics = definitions.stream().flatMap(track -> track.topics().stream()).toList();
        for (TopicEntry topic : allTopics) {
            saveObjectives(topicIds.get(topic.id()), topic.learningObjectives(), objectiveLevel);
            saveResources(topicIds.get(topic.id()), topic.resources(), resourceLevel);
        }

        return new ImportReport(List.of(trackLevel.report(), skillLevel.report(), moduleLevel.report(),
                topicLevel.report(), savePrerequisites(allTopics, topicIds, slugs), objectiveLevel.report(),
                resourceLevel.report()));
    }

    /**
     * An objective is the same if its text is; otherwise, a new text takes over the row that was at its position, so
     * fixing a typo does not leave the old text behind.
     */
    private void saveObjectives(long topicId, List<String> descriptions, Level<LearningObjective> level) {
        List<LearningObjective> unmatched = new ArrayList<>(objectives.findByTopicIdOrderBySortOrderAscIdAsc(topicId));
        Map<String, LearningObjective> matches = new HashMap<>();
        for (String description : descriptions) {
            take(unmatched, objective -> objective.description().equals(description), matches, description);
        }
        for (int i = 0; i < descriptions.size(); i++) {
            int order = i + 1;
            if (!matches.containsKey(descriptions.get(i))) {
                take(unmatched, objective -> objective.sortOrder() == order, matches, descriptions.get(i));
            }
            LearningObjective existing = matches.get(descriptions.get(i));
            level.save(existing, new LearningObjective(
                    existing == null ? null : existing.id(), topicId, descriptions.get(i), order));
        }
    }

    /**
     * A resource is the same if its title is; otherwise, if its URL is. Never by position: the consumption status of
     * each user points to the row, and must not end up on another resource.
     */
    private void saveResources(long topicId, List<ResourceEntry> entries, Level<LearningResource> level) {
        List<LearningResource> unmatched = new ArrayList<>(resources.findByTopicIdOrderBySortOrderAscIdAsc(topicId));
        Map<String, LearningResource> matches = new HashMap<>();
        for (ResourceEntry entry : entries) {
            take(unmatched, resource -> resource.title().equals(entry.title()), matches, entry.title());
        }
        int order = 0;
        for (ResourceEntry entry : entries) {
            if (!matches.containsKey(entry.title()) && entry.url() != null) {
                take(unmatched, resource -> entry.url().equals(resource.url()), matches, entry.title());
            }
            LearningResource existing = matches.get(entry.title());
            level.save(existing, new LearningResource(existing == null ? null : existing.id(), topicId, entry.type(),
                    entry.title(), entry.url(), entry.priority(), entry.notes(), ++order));
        }
    }

    private static <T> void take(List<T> unmatched, Predicate<T> condition, Map<String, T> matches, String key) {
        unmatched.stream().filter(condition).findFirst().ifPresent(row -> {
            unmatched.remove(row);
            matches.put(key, row);
        });
    }

    private ImportReport.Line savePrerequisites(List<TopicEntry> entries, Map<String, Long> topicIds,
            Map<Long, String> slugs) {
        Set<TopicPrerequisite> existing = new HashSet<>(prerequisites.findAll());
        Set<TopicPrerequisite> declared = new HashSet<>();
        int created = 0;
        for (TopicEntry topic : entries) {
            for (String prerequisite : topic.prerequisites()) {
                TopicPrerequisite row = new TopicPrerequisite(topicIds.get(topic.id()), topicIds.get(prerequisite));
                declared.add(row);
                if (!existing.contains(row)) {
                    prerequisites.add(row.topicId(), row.prerequisiteTopicId());
                    created++;
                }
            }
        }
        List<TopicPrerequisite> all = prerequisites.findAll();
        List<String> missing = all.stream()
                .filter(row -> !declared.contains(row))
                .map(row -> slugs.get(row.topicId()) + " -> " + slugs.get(row.prerequisiteTopicId()))
                .sorted()
                .toList();
        failOnCycle(all, slugs, missing);
        return new ImportReport.Line("topic_prerequisites", declared.size(), created, 0, declared.size() - created,
                missing, all.size());
    }

    /** The YAMLs have no cycle, but together with the prerequisites that were kept there may be one. */
    private static void failOnCycle(Collection<TopicPrerequisite> all, Map<Long, String> slugs, List<String> missing) {
        Map<String, List<String>> graph = all.stream().collect(Collectors.groupingBy(
                row -> slugs.get(row.topicId()), TreeMap::new,
                Collectors.mapping(row -> slugs.get(row.prerequisiteTopicId()), Collectors.toList())));
        PrerequisiteCycle.find(graph).ifPresent(cycle -> {
            throw new InvalidCurriculumException(List.of("Prerequisites form a cycle: " + cycle
                    + ". It includes a prerequisite that is only in the database; delete it from topic_prerequisites"
                    + " first. Only in the database: " + String.join(", ", missing)));
        });
    }

    /** Saves the rows of one table and keeps count. {@code key} identifies a row, for lookup and for the report. */
    private static final class Level<T> {

        private final String name;
        private final Supplier<List<T>> findAll;
        private final UnaryOperator<T> save;
        private final Function<T, String> key;
        private final Map<String, T> before;
        private final Set<T> seen = new HashSet<>();
        private int created;
        private int updated;
        private int unchanged;

        Level(String name, Supplier<List<T>> findAll, UnaryOperator<T> save, Function<T, String> key) {
            this.name = name;
            this.findAll = findAll;
            this.save = save;
            this.key = key;
            this.before = new HashMap<>();
            findAll.get().forEach(row -> before.put(key.apply(row), row));
        }

        T existing(String slug) {
            return before.get(slug);
        }

        T save(T existing, T wanted) {
            T saved = wanted;
            if (existing == null) {
                saved = save.apply(wanted);
                created++;
            } else if (existing.equals(wanted)) {
                unchanged++;
            } else {
                save.apply(wanted);
                updated++;
            }
            seen.add(saved);
            return saved;
        }

        ImportReport.Line report() {
            List<T> after = findAll.get();
            List<String> missing = after.stream().filter(row -> !seen.contains(row)).map(key).sorted().toList();
            return new ImportReport.Line(name, seen.size(), created, updated, unchanged, missing, after.size());
        }
    }
}
