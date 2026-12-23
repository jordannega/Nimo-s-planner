package com.example.data

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentGreen
import com.example.ui.theme.AccentOrange
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.AccentRed
import com.example.ui.theme.AccentYellow

enum class MindMapSide { LEFT, RIGHT }

data class CurriculumTopic(
    val id: String,
    val title: String
) {
    /** Sanitized Firestore document ID matching ^[a-zA-Z0-9_\-]+$. */
    val firestoreDocId: String
        get() = "t_" + id.replace('.', '_')
}

data class CurriculumSection(
    val id: String,
    val num: String,
    val title: String,
    val tag: String,
    val color: Color,
    val side: MindMapSide,
    val note: String,
    val topics: List<CurriculumTopic>
)

data class TimerPreset(
    val minutes: Int,
    val shortLabel: String,
    val modeLabel: String
)

object CalculusCurriculum {

    val sections: List<CurriculumSection> = listOf(
        CurriculumSection(
            id = "sec-1",
            num = "1",
            title = "How to Study",
            tag = "#Strategy",
            color = AccentRed,
            side = MindMapSide.RIGHT,
            note = "",
            topics = listOf(
                CurriculumTopic("1.1", "1.1. Active recall over re-reading"),
                CurriculumTopic("1.2", "1.2. Spaced repetition schedule"),
                CurriculumTopic("1.3", "1.3. Work examples before exercises"),
                CurriculumTopic("1.4", "1.4. Error log of missed problems"),
                CurriculumTopic("1.5", "1.5. Timed practice sets")
            )
        ),
        CurriculumSection(
            id = "sec-2",
            num = "2",
            title = "Ch 1 · Functions & Models",
            tag = "#Week 1",
            color = AccentPink,
            side = MindMapSide.RIGHT,
            note = "Pages 7–76. Focus: function representations, transformations, and the catalog of elementary functions — everything later chapters assume.",
            topics = listOf(
                CurriculumTopic("2.1", "1.1 Four Ways to Represent a Function"),
                CurriculumTopic("2.2", "1.2 Mathematical Models: Catalog of Functions"),
                CurriculumTopic("2.3", "1.3 New Functions from Old Functions"),
                CurriculumTopic("2.4", "1.4 Exponential Functions"),
                CurriculumTopic("2.5", "1.5 Inverse Functions & Logarithms"),
                CurriculumTopic("2.6", "Review + Principles of Problem Solving")
            )
        ),
        CurriculumSection(
            id = "sec-3",
            num = "3",
            title = "Ch 2 · Limits & Derivatives",
            tag = "#Week 2",
            color = AccentPurple,
            side = MindMapSide.RIGHT,
            note = "Pages 77–172. Focus: limit laws, continuity, and the derivative as a limit — the conceptual foundation for all of differentiation.",
            topics = listOf(
                CurriculumTopic("3.1", "2.1 The Tangent and Velocity Problems"),
                CurriculumTopic("3.2", "2.2 The Limit of a Function"),
                CurriculumTopic("3.3", "2.3 Calculating Limits Using the Limit Laws"),
                CurriculumTopic("3.4", "2.4 The Precise Definition of a Limit"),
                CurriculumTopic("3.5", "2.5 Continuity"),
                CurriculumTopic("3.6", "2.6 Limits at Infinity; Horizontal Asymptotes"),
                CurriculumTopic("3.7", "2.7 Derivatives and Rates of Change"),
                CurriculumTopic("3.8", "2.8 The Derivative as a Function"),
                CurriculumTopic("3.9", "Review + Problems Plus")
            )
        ),
        CurriculumSection(
            id = "sec-4",
            num = "4",
            title = "Ch 3 · Differentiation Rules",
            tag = "#Week 3",
            color = AccentRed,
            side = MindMapSide.RIGHT,
            note = "Pages 173–278. Focus: fluency with rules — this is the chapter where speed and accuracy matter most. Drill until automatic.",
            topics = listOf(
                CurriculumTopic("4.1", "3.1 Derivatives of Polynomials & Exponentials"),
                CurriculumTopic("4.2", "3.2 The Product and Quotient Rules"),
                CurriculumTopic("4.3", "3.3 Derivatives of Trigonometric Functions"),
                CurriculumTopic("4.4", "3.4 The Chain Rule"),
                CurriculumTopic("4.5", "3.5 Implicit Differentiation"),
                CurriculumTopic("4.6", "3.6 Derivatives of Log & Inverse Trig Functions"),
                CurriculumTopic("4.7", "3.7 Rates of Change in the Sciences"),
                CurriculumTopic("4.8", "3.8 Exponential Growth and Decay"),
                CurriculumTopic("4.9", "3.9 Related Rates"),
                CurriculumTopic("4.10", "3.10 Linear Approximations & Differentials"),
                CurriculumTopic("4.11", "3.11 Hyperbolic Functions"),
                CurriculumTopic("4.12", "Review + Problems Plus")
            )
        ),
        CurriculumSection(
            id = "sec-5",
            num = "5",
            title = "Ch 4 · Applications of Differentiation",
            tag = "#Week 4",
            color = AccentOrange,
            side = MindMapSide.LEFT,
            note = "Pages 279–370. Focus: using derivatives to analyze and sketch functions and to solve optimization problems — the most exam-heavy chapter.",
            topics = listOf(
                CurriculumTopic("5.1", "4.1 Maximum and Minimum Values"),
                CurriculumTopic("5.2", "4.2 The Mean Value Theorem"),
                CurriculumTopic("5.3", "4.3 What Derivatives Tell Us About Graphs"),
                CurriculumTopic("5.4", "4.4 Indeterminate Forms & l'Hôpital's Rule"),
                CurriculumTopic("5.5", "4.5 Summary of Curve Sketching"),
                CurriculumTopic("5.6", "4.6 Graphing with Calculus and Technology"),
                CurriculumTopic("5.7", "4.7 Optimization Problems"),
                CurriculumTopic("5.8", "4.8 Newton's Method"),
                CurriculumTopic("5.9", "4.9 Antiderivatives"),
                CurriculumTopic("5.10", "Review")
            )
        ),
        CurriculumSection(
            id = "sec-6",
            num = "6",
            title = "Ch 5 · Integrals",
            tag = "#Week 5",
            color = AccentYellow,
            side = MindMapSide.LEFT,
            note = "Pages 371–434. Focus: the definite integral as a limit of sums, and the Fundamental Theorem of Calculus linking derivatives and integrals.",
            topics = listOf(
                CurriculumTopic("6.1", "5.1 The Area and Distance Problems"),
                CurriculumTopic("6.2", "5.2 The Definite Integral"),
                CurriculumTopic("6.3", "5.3 The Fundamental Theorem of Calculus"),
                CurriculumTopic("6.4", "5.4 Indefinite Integrals & Net Change"),
                CurriculumTopic("6.5", "5.5 The Substitution Rule"),
                CurriculumTopic("6.6", "Review + Problems Plus")
            )
        ),
        CurriculumSection(
            id = "sec-7",
            num = "7",
            title = "Ch 6 · Applications of Integration",
            tag = "#Week 6",
            color = AccentGreen,
            side = MindMapSide.LEFT,
            note = "Pages 435–481. Focus: setting up integrals for areas, volumes, work, and average value — practice choosing the right method (disks vs shells).",
            topics = listOf(
                CurriculumTopic("7.1", "6.1 Areas Between Curves"),
                CurriculumTopic("7.2", "6.2 Volumes"),
                CurriculumTopic("7.3", "6.3 Volumes by Cylindrical Shells"),
                CurriculumTopic("7.4", "6.4 Work"),
                CurriculumTopic("7.5", "6.5 Average Value of a Function"),
                CurriculumTopic("7.6", "Review + Problems Plus")
            )
        ),
        CurriculumSection(
            id = "sec-8",
            num = "8",
            title = "Self-Check & Review",
            tag = "#Ongoing",
            color = AccentCyan,
            side = MindMapSide.LEFT,
            note = "",
            topics = listOf(
                CurriculumTopic("8.1", "8.1. Weekly self-test under timed conditions"),
                CurriculumTopic("8.2", "8.2. Redo every missed problem after 3 days"),
                CurriculumTopic("8.3", "8.3. Rewrite key formulas from memory"),
                CurriculumTopic("8.4", "8.4. Past exam papers, full length"),
                CurriculumTopic("8.5", "8.5. Teach each concept aloud (Feynman technique)")
            )
        )
    )

    val allTags: List<String> = listOf(
        "All", "#Strategy", "#Week 1", "#Week 2", "#Week 3", "#Week 4", "#Week 5", "#Week 6", "#Ongoing"
    )

    val errorChapters: List<String> = listOf(
        "Ch 1 · Functions & Models",
        "Ch 2 · Limits & Derivatives",
        "Ch 3 · Differentiation Rules",
        "Ch 4 · Applications of Differentiation",
        "Ch 5 · Integrals",
        "Ch 6 · Applications of Integration"
    )

    val mistakeTypes: List<String> = listOf(
        "Concept Gap",
        "Algebra / Sign Error",
        "Formula Forgotten",
        "Setup / Strategy",
        "Careless / Time Pressure"
    )

    val timerPresets: List<TimerPreset> = listOf(
        TimerPreset(25, "25m Focus", "Focus"),
        TimerPreset(15, "15m Timed", "Focus"),
        TimerPreset(45, "45m Exam", "Exam"),
        TimerPreset(5, "5m Break", "Break")
    )

    val validSectionIds: Set<String> = sections.map { it.id }.toSet()
}
