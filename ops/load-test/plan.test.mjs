import assert from 'node:assert/strict';
import { test } from 'node:test';
import { canLaunch, chooseJourney, scoreArrived, studentClass } from './plan.mjs';

test('selects each journey from its share of the approved weights', () => {
    const weights = [1, 2, 1, 4];
    assert.equal(chooseJourney(weights, 0), 'home');
    assert.equal(chooseJourney(weights, 0.125), 'catalog');
    assert.equal(chooseJourney(weights, 0.375), 'roadmap');
    assert.equal(chooseJourney(weights, 0.5), 'practice');
});

test('assigns exactly 30 distinct students to each of the 50 classes', () => {
    const classes = Array.from({ length: 50 }, (_, index) => ({ id: index + 1 }));
    const counts = classes.map(() => 0);
    for (let student = 1; student <= 1500; student++) {
        counts[studentClass({ classes, classSize: 30 }, student).id - 1]++;
    }
    assert.deepEqual(counts, classes.map(() => 30));
});

test('requires a launch in the common window and a matching numeric grade by the deadline', () => {
    assert.equal(canLaunch(2999, 3000), false);
    assert.equal(canLaunch(3000, 3000), true);
    assert.equal(canLaunch(3999, 3000), true);
    assert.equal(canLaunch(4000, 3000), false);
    assert.equal(scoreArrived({ attemptId: 7, finalScore: 0 }, 7, 5000, 5000), true);
    assert.equal(scoreArrived({ attemptId: 7, finalScore: null }, 7, 5000, 5000), false);
    assert.equal(scoreArrived({ attemptId: 8, finalScore: 70 }, 7, 5000, 5000), false);
    assert.equal(scoreArrived({ attemptId: 7, finalScore: 70 }, 7, 5001, 5000), false);
});
