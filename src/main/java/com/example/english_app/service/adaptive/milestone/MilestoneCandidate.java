package com.example.english_app.service.adaptive.milestone;

import com.example.english_app.entity.enums.MilestoneType;
import com.fasterxml.jackson.databind.node.ObjectNode;

public record MilestoneCandidate(MilestoneType type, String key, ObjectNode payload) {
}

