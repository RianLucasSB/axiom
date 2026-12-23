package com.axiom.execution;

import java.util.List;

/**
 * The Topic suggested to the current user, with the Activities still to be done and why it was suggested: every one of
 * its {@code satisfiedPrerequisites} is done, and no earlier Topic of the same kind of track is available. It is about
 * content progress and says nothing about Mastery (ADR-0003).
 */
record NextTopic(
        String trackKind,
        String trackTitle,
        String slug,
        String title,
        boolean inProgress,
        List<String> satisfiedPrerequisites,
        List<Activity> activities) {
}
