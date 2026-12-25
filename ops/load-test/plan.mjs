export const journeys = ['home', 'catalog', 'roadmap', 'practice'];
export const burstWindowMs = 1000;

export function chooseJourney(weights, random) {
    let offset = random * weights.reduce((total, weight) => total + weight, 0);
    for (let i = 0; i < weights.length; i++) {
        offset -= weights[i];
        if (offset < 0) return journeys[i];
    }
    return journeys[journeys.length - 1];
}

export function studentClass(fixture, student) {
    return fixture.classes[Math.floor((student - 1) / fixture.classSize)];
}

export function canLaunch(now, releaseAt) {
    return now >= releaseAt && now < releaseAt + burstWindowMs;
}

export function scoreArrived(result, sessionId, now, deadline) {
    return result?.attemptId === sessionId && Number.isFinite(result.finalScore) && now <= deadline;
}
