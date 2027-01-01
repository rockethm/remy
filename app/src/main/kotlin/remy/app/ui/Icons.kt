package remy.app.ui

import remy.core.Category
import remy.core.DoseUnit
import remy.core.Reminder

/** Line icons on a 24 by 24 grid. */
val ICONS = mapOf(
    "pill" to "M10.2 20.2a4.5 4.5 0 0 1-6.4-6.4l10-10a4.5 4.5 0 0 1 6.4 6.4zM8.8 8.8l6.4 6.4",
    "tablet" to "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 0 0 0-17zM7.5 12h9",
    "drop" to "M12 3.2c3.4 3.9 6 7 6 10.6a6 6 0 0 1-12 0c0-3.6 2.6-6.7 6-10.6z",
    "leaf" to "M5 19c0-9 5-14 15-14c0 10-5 15-12 14M5 20c1.5-4.5 4.5-7.5 9-9.5",
    "walk" to "M13.5 3.5a1.6 1.6 0 1 0 0 3.2a1.6 1.6 0 0 0 0-3.2zM7 12l3-3.5 3.5.5 2 3.5 3 .5M12.5 9.5l-1.5 5 3 2.5 1 4M10.5 15l-1.5 3-3 2",
    "bell" to "M6 10a6 6 0 0 1 12 0c0 5 2 6.5 2 6.5H4S6 15 6 10zM10 20h4",
    "today" to "M6 4.5h12a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1-2.5 2.5H6A2.5 2.5 0 0 1 3.5 18V7A2.5 2.5 0 0 1 6 4.5zM8 2.5v4M16 2.5v4",
    "date" to "M6 4.5h12a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1-2.5 2.5H6A2.5 2.5 0 0 1 3.5 18V7A2.5 2.5 0 0 1 6 4.5zM8 2.5v4M16 2.5v4M3.8 10h16.4",
    "gear" to "M10 3h4l.6 2.6 1.9 1.1 2.6-.8 2 3.5-2 1.8v1.6l2 1.8-2 3.5-2.6-.8-1.9 1.1L14 21h-4l-.6-2.6-1.9-1.1-2.6.8-2-3.5 2-1.8v-1.6l-2-1.8 2-3.5 2.6.8 1.9-1.1zM12 9a3 3 0 1 0 0 6a3 3 0 0 0 0-6z",
    "check" to "M5 12.5l4.5 4.5L19 7.5",
    "battery" to "M4.5 7.5h12a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-12a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2zM21.5 10.5v3M6 11v2",
    "sound" to "M4 9.5v5h3.5L12 18.5v-13L7.5 9.5zM15.5 9a4 4 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11",
    "clock" to "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 0 0 0-17zM12 7.5V12l3 2",
    "lock" to "M7 10.5h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2zM8 10.5V8a4 4 0 0 1 8 0v2.5",
    "palette" to "M12 3.5a8.5 8.5 0 0 0 0 17c1.5 0 2-1 1.5-2.2c-.6-1.5.3-2.8 2-2.8h1.5c2 0 3.5-1.4 3.5-3.6C20.5 7 16.7 3.5 12 3.5zM7.5 11.5v.01M10.5 7.8v.01M15 8v.01",
    "moon" to "M19.5 14.5A8 8 0 0 1 9.5 4.5a8 8 0 1 0 10 10z",
    "label" to "M4 7V5h16v2M12 5v14M9 19h6",
    "save" to "M12 4v11M7.5 11l4.5 4.5L16.5 11M4.5 19.5h15",
    "open" to "M12 15.5v-11M7.5 9L12 4.5 16.5 9M4.5 19.5h15",
    "refresh" to "M19.5 12a7.5 7.5 0 1 1-2.2-5.3L19.5 9M19.5 4.5V9H15",
    "offline" to "M4 4l16 16M8.5 15.5a5 5 0 0 1 7 0M5.5 12.2a9.5 9.5 0 0 1 4-2.3M14 9.8a9.5 9.5 0 0 1 4.5 2.4M12 19v.01",
    "globe" to "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 0 0 0-17zM3.5 12h17M12 3.5c-5 5-5 12 0 17c5-5 5-12 0-17z",
    "code" to "M8.5 7L3.5 12l5 5M15.5 7l5 5-5 5",
    "glass" to "M5.5 4h13l-1.5 16h-10zM6.2 11h11.6",
    "food" to "M7 3.5v17M4.5 3.5v4.5a2.5 2.5 0 0 0 5 0V3.5M17 20.5v-17c-2.5 1-3.5 4-3.5 8.5H17",
    "paw" to "M12 12c-2.8 0-5.5 2.8-5.5 5.3c0 1.7 1.2 2.7 2.7 2.7c1.1 0 1.8-.5 2.8-.5s1.7.5 2.8.5c1.5 0 2.7-1 2.7-2.7c0-2.5-2.7-5.3-5.5-5.3zM9.2 4a1.4 2 0 1 0 0 4a1.4 2 0 0 0 0-4zM14.8 4a1.4 2 0 1 0 0 4a1.4 2 0 0 0 0-4zM4.8 8.5a1.3 1.9 0 1 0 0 3.8a1.3 1.9 0 0 0 0-3.8zM19.2 8.5a1.3 1.9 0 1 0 0 3.8a1.3 1.9 0 0 0 0-3.8z",
    "star" to "M12 3.8l2.5 5.2 5.7.8-4.1 4 1 5.7-5.1-2.7-5.1 2.7 1-5.7-4.1-4 5.7-.8z",
    "heart" to "M12 20c-5-3.5-8.5-6.8-8.5-10.8a4.5 4.5 0 0 1 8.5-2.2a4.5 4.5 0 0 1 8.5 2.2c0 4-3.5 7.3-8.5 10.8z",
    "book" to "M12 6.5c-2-1.5-5-2-8-2v13c3 0 6 .5 8 2c2-1.5 5-2 8-2v-13c-3 0-6 .5-8 2zM12 6.5v13",
    "home" to "M4 11l8-7 8 7v9h-5.5v-5.5h-5V20H4z",
    "bag" to "M5.5 8h13l1 12.5h-15zM8.5 10.5V7a3.5 3.5 0 0 1 7 0v3.5",
    "card" to "M5 5.5h14a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2zM3 10h18M6.5 15h3",
    "phone" to "M8 3.5h8a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2zM11 17.5h2",
    "sun" to "M12 8a4 4 0 1 0 0 8a4 4 0 0 0 0-8zM12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M18.7 5.3l-1.4 1.4M6.7 17.3l-1.4 1.4",
    "bolt" to "M13 3L5 13.5h6L10 21l8-10.5h-6z",
    "music" to "M9 18V5.5l10-2V16M9 18a2.5 2.5 0 1 1-5 0a2.5 2.5 0 0 1 5 0zM19 16a2.5 2.5 0 1 1-5 0a2.5 2.5 0 0 1 5 0z",
    "gift" to "M4 8.5h16v4H4zM5.5 12.5V20h13v-7.5M12 8.5V20M12 8.5c-5 0-5-5-2.5-5S12 8.5 12 8.5zM12 8.5c5 0 5-5 2.5-5S12 8.5 12 8.5z",
    "flag" to "M6 21V4h12l-2.5 4 2.5 4H6",
    "mail" to "M5 5.5h14a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2zM3.5 7.5l8.5 6 8.5-6",
    "trash" to "M5 7h14M9.5 7V4h5v3M6.5 7l1 13.5h9L17.5 7M10.5 11v5.5M13.5 11v5.5",
    "stop" to "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 0 0 0-17zM9.5 9.5h5v5h-5z",
    "bars" to "M4 13h3.5v7H4zM10.2 4h3.5v16h-3.5zM16.5 9H20v11h-3.5z",
    "back" to "M19 12H5M11 6l-6 6 6 6",
    "close" to "M6 6l12 12M18 6L6 18",
    "plus" to "M12 6v12M6 12h12",
    "add" to "M12 5v14M5 12h14",
    "minus" to "M6 12h12",
    "left" to "M15 6l-6 6 6 6",
    "right" to "M9 6l6 6-6 6",
    "up" to "M6 15l6-6 6 6",
    "down" to "M6 9l6 6 6-6",
    "pick" to "M7 10l5 5 5-5",
    "play" to "M8 5.5v13l10.5-6.5z",
)

/** The icons on offer for the "General" category. */
val OWN_ICONS = listOf(
    "bell" to "Bell",
    "star" to "Star",
    "heart" to "Heart",
    "book" to "Book",
    "home" to "Home",
    "bag" to "Shopping bag",
    "card" to "Payment card",
    "phone" to "Phone",
    "mail" to "Letter",
    "clock" to "Clock",
    "sun" to "Sun",
    "bolt" to "Energy",
    "music" to "Music",
    "gift" to "Gift",
    "flag" to "Flag",
    "trash" to "Trash",
    "palette" to "Paint",
    "code" to "Code",
)

val Category.icon: String?
    get() = when (this) {
        Category.MED -> "pill"
        Category.WATER -> "glass"
        Category.MOVE -> "walk"
        Category.FOOD -> "food"
        Category.PLANTS -> "leaf"
        Category.PET -> "paw"
        Category.VISIT -> "today"
        Category.SLEEP -> "moon"
        Category.OTHER -> null
    }

val Reminder.icon: String
    get() = if (isMed) when (unit) {
        DoseUnit.TABLET -> "tablet"
        DoseUnit.CAPSULE -> "pill"
        DoseUnit.DROP, DoseUnit.ML -> "drop"
    } else category.icon ?: ownIcon
