package com.fakenews.system.service.impl;

import java.util.List;

record AdminTrainingLogSnapshot(
        String stage,
        Integer currentEpoch,
        Integer totalEpochs,
        Double progressPercent,
        String latestLine,
        List<String> lines
) {
}
