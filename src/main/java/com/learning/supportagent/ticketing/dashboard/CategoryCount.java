package com.learning.supportagent.ticketing.dashboard;

import com.learning.supportagent.agent.Category;

/** How many analyzed tickets have a category. */
public record CategoryCount(Category category, long tickets) {
}
