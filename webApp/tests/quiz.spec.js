const { test, expect } = require('@playwright/test');
const fs = require('node:fs');
const path = require('node:path');

const manifest = JSON.parse(fs.readFileSync(path.join(__dirname, '../../content/manifest.json')));
const image = name => {
  const index = name === 'frog' ? manifest.backgrounds.stages.length - 1 : 0;
  return 'data:image/png;base64,' + fs.readFileSync(path.join(__dirname, '../../content', decodeURIComponent(manifest.backgrounds.stages[index]))).toString('base64');
};
const stageImage = index => 'data:image/png;base64,' + fs.readFileSync(path.join(__dirname, '../../content', decodeURIComponent(manifest.backgrounds.stages[index]))).toString('base64');
const answerLabel = (question, correct) => {
  const index = question.answers.findIndex(answer => (answer.id === question.correctAnswerId) === correct);
  return `${index + 1}. ${question.answers[index].text}`;
};
test.beforeEach(async ({ page }, testInfo) => {
  if (!testInfo.title.startsWith('finale:')) {
    await page.route('**/sample/manifest.json', route => route.fulfill({ json: { ...manifest, finaleVideoUrl: null } }));
  }
});

async function sample(page) {
  await page.goto('/');
  await expect(page.getByRole('button', { name: 'Voorbeeld spelen' })).toBeEnabled();
  const reduce = page.getByRole('button', { name: 'Minder beweging', exact: true });
  if (await reduce.count()) await reduce.click();
  await page.getByRole('button', { name: 'Voorbeeld spelen' }).click();
  await expect(page.getByRole('button', { name: 'Start de quiz' })).toBeVisible();
  await expect(page.locator('.background').first()).toHaveAttribute('src', image('portrait'));
  await page.getByRole('button', { name: 'Start de quiz' }).click();
}

test('all wrong transforms completely; choices lock during feedback', async ({ page }, testInfo) => {
  const errors = [];
  page.on('pageerror', error => errors.push(error.message));
  await sample(page);
  expect(manifest.questions).toHaveLength(8);
  const frames = new Set([0]);
  for (const [index, question] of manifest.questions.entries()) {
    const choice = answerLabel(question, false);
    await page.getByRole('button', { name: choice, exact: true }).click();
    await expect(page.getByText('Helaas! Je wordt een beetje meer kikker.', { exact: true })).toBeVisible();
    await expect(page.locator('.answers button').first()).toBeDisabled();
    const last = manifest.backgrounds.stages.length - 1;
    const stage = index + 1 === manifest.questions.length ? last : Math.min(last - 1, Math.round((index + 1) / manifest.questions.length * last));
    frames.add(stage);
    await expect(page.locator('.background').first()).toHaveAttribute('src', stageImage(stage));
    await expect(page.locator('.background').nth(1)).toHaveCSS('opacity', '0');
    await page.getByRole('button', { name: /Volgende vraag|Bekijk het resultaat/ }).click();
  }
  expect(frames.size).toBe(8);
  await expect(page.getByRole('heading', { name: '0 van 8 goed' })).toBeVisible();
  await expect(page.locator('.background').first()).toHaveAttribute('src', image('frog'));
  await page.screenshot({ path: testInfo.outputPath('results.png'), fullPage: true });
  expect(errors).toEqual([]);
});

test('all correct retains portrait and changes feedback background', async ({ page }) => {
  await sample(page);
  for (const question of manifest.questions) {
    const choice = answerLabel(question, true);
    await page.getByRole('button', { name: choice, exact: true }).click();
    await expect(page.locator('.feedback-layer')).toHaveClass(/correct/);
    await expect(page.locator('.background').first()).toHaveAttribute('src', image('portrait'));
    await page.getByRole('button', { name: /Volgende vraag|Bekijk het resultaat/ }).click();
  }
  await expect(page.getByRole('heading', { name: '8 van 8 goed' })).toBeVisible();
});

test('answer feedback frame is visible only during feedback and stays out of image-only mode', async ({ page }, testInfo) => {
  await sample(page);
  const frame = page.locator('.feedback-layer');
  await expect(frame).not.toHaveClass(/correct|wrong/);
  await page.getByRole('button', { name: answerLabel(manifest.questions[0], true), exact: true }).click();
  await expect(frame).toHaveClass(/correct/);
  await expect(frame).toHaveCSS('border-top-width', '6px');
  await expect(frame).toHaveCSS('border-top-color', 'rgb(56, 207, 128)');
  await expect(page.locator('.answers .answer-selected.correct')).toBeDisabled();
  await expect(page.locator('.answers button:visible')).toHaveCount(1);
  await expect(page.locator('.feedback.correct .correct-answer')).toHaveText('Juiste antwoord: December');
  await page.screenshot({ path: testInfo.outputPath('correct-feedback.png') });
  await page.getByRole('button', { name: 'Alleen beeld' }).click();
  await expect(frame).not.toHaveClass(/correct|wrong/);
  await page.getByRole('button', { name: 'Toon quiz' }).click();
  await expect(frame).toHaveClass(/correct/);
  await page.getByRole('button', { name: 'Volgende vraag' }).click();
  await expect(frame).not.toHaveClass(/correct|wrong/);
  await page.getByRole('button', { name: answerLabel(manifest.questions[1], false), exact: true }).click();
  await expect(frame).toHaveClass(/wrong/);
  await expect(frame).toHaveCSS('border-top-width', '6px');
  await expect(frame).toHaveCSS('border-top-color', 'rgb(229, 96, 96)');
  await expect(page.locator('.answers .answer-selected.wrong')).toBeDisabled();
  await expect(page.locator('.answers button:visible')).toHaveCount(1);
  await expect(page.locator('.feedback.wrong .correct-answer')).toHaveText('Juiste antwoord: Onze schoen');
  await page.screenshot({ path: testInfo.outputPath('wrong-feedback.png') });
});

test('quiz utility icons retain labels, focus, and image-only behavior', async ({ page }) => {
  await sample(page);
  const fullscreen = page.getByRole('button', { name: 'Volledig scherm' });
  if (await fullscreen.count()) await expect(fullscreen.locator('svg use')).toHaveAttribute('href', 'utility-icons.svg#fullscreen');
  const imageOnly = page.getByRole('button', { name: 'Alleen beeld' });
  await expect(imageOnly).toHaveAttribute('title', 'Alleen beeld');
  await expect(imageOnly.locator('svg use')).toHaveAttribute('href', 'utility-icons.svg#image');
  await expect(page.getByRole('button', { name: 'Inhoud', exact: true }).locator('svg use')).toHaveAttribute('href', 'utility-icons.svg#content');
  await imageOnly.click();
  const showQuiz = page.getByRole('button', { name: 'Toon quiz' });
  await expect(showQuiz).toBeFocused();
  await expect(showQuiz.locator('svg use')).toHaveAttribute('href', 'utility-icons.svg#quiz');
  await showQuiz.click();
  await expect(page.locator('.answers button').first()).toBeFocused();
});

for (const viewport of [{ width: 750, height: 560 }, { width: 960, height: 540 }, { width: 1280, height: 720 }, { width: 834, height: 1194 }]) {
  test(`bundled frog remains clear at ${viewport.width}x${viewport.height}`, async ({ page }, testInfo) => {
    await page.setViewportSize(viewport);
    await sample(page);
    if (viewport.width === 750) {
      expect((await page.locator('.rail').boundingBox()).width).toBeGreaterThan(180);
      expect((await page.locator('.question-counter').boundingBox()).height).toBeLessThan(30);
      await page.screenshot({ path: testInfo.outputPath('question.png') });
    }
    for (const [index, question] of manifest.questions.entries()) {
      await page.getByRole('button', { name: answerLabel(question, false), exact: true }).click();
      if (index < manifest.questions.length - 1) await page.getByRole('button', { name: 'Volgende vraag' }).click();
    }
    await expect(page.locator('.background').first()).toHaveAttribute('src', image('frog'));
    const background = await page.locator('.background').first().boundingBox();
    const rail = await page.locator('.rail').boundingBox();
    // Conservative bounds of both eyes and mouth in the bundled 940x1118 image.
    const face = {
      left: background.x + background.width * 270 / 940,
      top: background.y + background.height * 370 / 1118,
      right: background.x + background.width * 655 / 940,
      bottom: background.y + background.height * 745 / 1118,
    };
    expect(rail.x + rail.width).toBeLessThan(face.left);
    expect(face.left).toBeGreaterThan(6);
    expect(face.right).toBeLessThan(viewport.width - 6);
    expect(face.top).toBeGreaterThan(6);
    expect(face.bottom).toBeLessThan(viewport.height - 6);
    await page.screenshot({ path: testInfo.outputPath('frog-feedback.png') });
    await page.getByRole('button', { name: 'Bekijk het resultaat' }).click();
    await page.screenshot({ path: testInfo.outputPath('frog-results.png') });
    await page.getByRole('button', { name: 'Alleen beeld' }).click();
    await page.screenshot({ path: testInfo.outputPath('frog-image-only.png') });
  });
}

test('mixed results and saved session survive reload; restart clears answers', async ({ page }) => {
  await sample(page);
  await page.getByRole('button', { name: '2. Juni', exact: true }).click();
  await page.getByRole('button', { name: 'Volgende vraag' }).click();
  await page.reload();
  await page.getByRole('button', { name: 'Opgeslagen quiz hervatten' }).click();
  await expect(page.getByText('Vraag 2 van 8', { exact: true })).toBeVisible();
  for (const question of manifest.questions.slice(1)) {
    await page.getByRole('button', { name: answerLabel(question, true), exact: true }).click();
    await page.getByRole('button', { name: /Volgende vraag|Bekijk het resultaat/ }).click();
  }
  await expect(page.getByRole('heading', { name: '7 van 8 goed' })).toBeVisible();
  await expect(page.locator('.background').first()).not.toHaveAttribute('src', image('frog'));
  await page.getByRole('button', { name: 'Opnieuw spelen' }).click();
  await page.getByRole('button', { name: 'Bevestigen', exact: true }).click();
  await expect(page.getByRole('button', { name: 'Start de quiz' })).toBeVisible();
});

test('invalid URL is explicit and cached content can be chosen', async ({ page }) => {
  await sample(page);
  await page.getByRole('button', { name: 'Inhoud', exact: true }).click();
  await page.getByRole('button', { name: 'Bevestigen', exact: true }).click();
  await page.getByLabel('URL van manifest.json').fill('http://example.org/content.json');
  await page.getByRole('button', { name: 'Inhoud laden', exact: true }).click();
  await expect(page.getByRole('alert')).toContainText('HTTPS');
  await page.getByRole('button', { name: 'Offline spelen (4)' }).click();
  await expect(page.getByRole('button', { name: 'Start de quiz' })).toBeVisible();
});

test('remote manifest uses external poem and images; content errors do not start quiz', async ({ page }) => {
  const manifest = JSON.parse(fs.readFileSync(path.join(__dirname, '../../content/manifest.json')));
  manifest.finaleVideoUrl = null;
  await page.route('https://quiz.example/**', route => {
    const file = decodeURIComponent(new URL(route.request().url()).pathname.slice(1));
    if (file === 'manifest.json') return route.fulfill({ json: manifest });
    return route.fulfill({
      body: fs.readFileSync(path.join(__dirname, '../../content', file)),
      contentType: file.endsWith('.png') ? 'image/png' : 'text/plain; charset=utf-8',
    });
  });
  await page.goto('/');
  await page.getByLabel('URL van manifest.json').fill('https://quiz.example/manifest.json');
  await page.getByRole('button', { name: 'Inhoud laden' }).click();
  await expect(page.getByRole('button', { name: 'Start de quiz' })).toBeVisible();
  await expect(page.locator('.poem')).toContainText('De winter brengt ons licht en lach');
});

test('keyboard can start quiz and submit a focused answer without clipping', async ({ page }) => {
  await sample(page);
  await expect(page.locator('.answers button').first()).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.getByText('Goed! Je blijft zoals je bent.', { exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Volgende vraag' })).toBeFocused();
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth);
  expect(overflow).toBe(false);
});

test('HTTP failures and corrupt images do not start a quiz', async ({ page }) => {
  await page.route('https://missing.example/manifest.json', route => route.fulfill({ status: 404, body: 'missing' }));
  await page.goto('/');
  await page.getByLabel('URL van manifest.json').fill('https://missing.example/manifest.json');
  await page.getByRole('button', { name: 'Inhoud laden' }).click();
  await expect(page.getByRole('alert')).toContainText('404');
  await expect(page.getByRole('button', { name: 'Start de quiz' })).toHaveCount(0);

  const manifest = JSON.parse(fs.readFileSync(path.join(__dirname, '../../content/manifest.json')));
  manifest.finaleVideoUrl = null;
  const corrupt = Buffer.alloc(24);
  Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]).copy(corrupt);
  corrupt.writeUInt32BE(1, 16);
  corrupt.writeUInt32BE(1, 20);
  await page.route('https://corrupt.example/**', route => {
    const file = new URL(route.request().url()).pathname.slice(1);
    if (file === 'manifest.json') return route.fulfill({ json: manifest });
    if (file === 'poem.txt') return route.fulfill({ body: 'Een gedicht', contentType: 'text/plain' });
    return route.fulfill({ body: corrupt, contentType: 'image/png' });
  });
  await page.getByLabel('URL van manifest.json').fill('https://corrupt.example/manifest.json');
  await page.getByRole('button', { name: 'Inhoud laden' }).click();
  await expect(page.getByRole('alert')).toContainText('achtergrondbeeld');
  await expect(page.getByRole('button', { name: 'Start de quiz' })).toHaveCount(0);
});

test('finale: full movie is preloaded before quiz and plays offline with remote controls', async ({ page, context }) => {
    test.setTimeout(120_000);
    let releaseMovie;
    const gate = new Promise(resolve => { releaseMovie = resolve; });
    let requested = false;
    let movieRequests = 0;
    await page.route('**/sample/videos/finale.mp4', async route => {
      movieRequests++;
      requested = true;
      await gate;
      await route.fulfill({ path: path.join(__dirname, '../../content/videos/finale.mp4'), contentType: 'video/mp4' });
    });
    await page.goto('/');
    await page.getByRole('button', { name: 'Voorbeeld spelen' }).click();
    await expect.poll(() => requested).toBe(true);
    await expect(page.getByRole('button', { name: 'Start de quiz' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Voorbeeld spelen' })).toBeDisabled();
    releaseMovie();
    await expect(page.getByRole('button', { name: 'Start de quiz' })).toBeVisible({ timeout: 60_000 });
    const movie = page.locator('video');
    await expect(movie).toHaveAttribute('src', /^blob:/);
    await expect.poll(() => movie.evaluate(video => video.readyState)).toBeGreaterThanOrEqual(2);
    expect(await movie.evaluate(video => video.duration)).toBeCloseTo(23.009, 1);
    expect(await movie.evaluate(video => video.paused)).toBe(true);
    await context.setOffline(true);
    await page.getByRole('button', { name: 'Start de quiz' }).click();
    for (const question of manifest.questions) {
      await page.getByRole('button', { name: answerLabel(question, true), exact: true }).click();
      await page.getByRole('button', { name: /Volgende vraag|Bekijk het resultaat/ }).click();
    }
    await expect(movie).toBeVisible();
    await expect(page.locator('.game')).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Pauzeren' })).toBeFocused();
    await expect.poll(() => movie.evaluate(video => video.currentTime)).toBeGreaterThan(0.1);
    await page.keyboard.press('Enter');
    await expect(page.getByRole('button', { name: 'Afspelen', exact: true })).toBeFocused();
    expect(await movie.evaluate(video => video.paused)).toBe(true);
    await page.keyboard.press('Enter');
    await expect(page.getByRole('button', { name: 'Pauzeren' })).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await expect(page.getByRole('button', { name: 'Film opnieuw' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect.poll(() => movie.evaluate(video => video.currentTime)).toBeLessThan(2);
    await movie.evaluate(video => { video.currentTime = video.duration - 0.3; });
    await expect(page.getByRole('heading', { name: '8 van 8 goed' })).toBeVisible({ timeout: 10_000 });
    await expect(movie).not.toBeVisible();
    await page.getByRole('button', { name: 'Bekijk de finalefilm' }).click();
    await expect(movie).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(movie).not.toBeVisible();
    await expect(page.getByRole('button', { name: 'Opnieuw spelen' })).toBeFocused();
    expect(movieRequests).toBe(1);
  });

  test('finale: corrupt movie is an explicit preload error and quiz never starts', async ({ page }) => {
    test.setTimeout(60_000);
    await page.route('**/sample/videos/finale.mp4', route => route.fulfill({
      body: Buffer.from([0, 0, 0, 20, 102, 116, 121, 112, 105, 115, 111, 109, 0, 0, 0, 0]),
      contentType: 'video/mp4',
    }));
    await page.goto('/');
    await page.getByRole('button', { name: 'Voorbeeld spelen' }).click();
    await expect(page.getByRole('alert')).toContainText('finalefilm', { timeout: 40_000 });
    await expect(page.getByRole('button', { name: 'Start de quiz' })).toHaveCount(0);
    await expect(page.locator('video')).toHaveCount(0);
  });

test('holding Enter does not advance feedback or submit another answer', async ({ page }) => {
  await sample(page);
  await page.keyboard.down('Enter');
  await expect(page.getByText('Goed! Je blijft zoals je bent.', { exact: true })).toBeVisible();
  await page.keyboard.down('Enter');
  await page.keyboard.up('Enter');
  await expect(page.getByText('Goed! Je blijft zoals je bent.', { exact: true })).toBeVisible();
  await expect(page.getByText('Vraag 1 van 8', { exact: true })).toBeVisible();
});

test('width-fitted image and 26-percent left glass rail preserve image-only progress', async ({ page }, testInfo) => {
  await sample(page);
  await expect(page.locator('.scrim')).toHaveCSS('display', 'none');
  const background = await page.locator('.background').first().boundingBox();
  expect(background.x).toBeCloseTo(0);
  expect(background.width).toBeCloseTo(page.viewportSize().width);
  expect(background.height / background.width).toBeCloseTo(1118 / 940);
  const panel = await page.locator('.rail').boundingBox();
  expect(panel.x).toBeLessThanOrEqual(4);
  expect(panel.x + panel.width).toBeLessThanOrEqual(page.viewportSize().width * 0.26);
  const controls = await page.locator('.rail button, .rail h2').evaluateAll(elements => elements.map(element => {
    const rect = element.getBoundingClientRect();
    return rect.right;
  }));
  for (const right of controls) expect(right).toBeLessThanOrEqual(page.viewportSize().width * 0.26);
  const blur = await page.locator('.rail').evaluate(element => getComputedStyle(element).backdropFilter || getComputedStyle(element).webkitBackdropFilter);
  expect(blur).toContain('blur(20px)');
  await page.screenshot({ path: testInfo.outputPath('left-glass.png') });
  await page.getByRole('button', { name: 'Alleen beeld' }).click();
  await expect(page.locator('.game')).toHaveCount(0);
  await expect(page.getByRole('button')).toHaveCount(1);
  await page.getByRole('button', { name: 'Toon quiz' }).click();
  await expect(page.getByText('Vraag 1 van 8', { exact: true })).toBeVisible();
  await expect(page.locator('.answers button').first()).toBeFocused();
});

async function remoteFocus(page, target, key = 'ArrowDown') {
  for (let step = 0; step < 150; step++) {
    if (await target.evaluate(element => element === document.activeElement)) return;
    await page.keyboard.press(key);
  }
  throw new Error(`Remote focus could not reach ${await target.textContent()}`);
}

test('remote-only setup, poem scrolling, eight answers and restart', async ({ page }, testInfo) => {
  await page.goto('/');
  const startSample = page.getByRole('button', { name: 'Voorbeeld spelen', exact: true });
  await expect(startSample).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.locator('.poem')).toBeFocused();
  await page.keyboard.press('ArrowDown');
  await expect.poll(() => page.locator('.poem').evaluate(element => element.scrollTop)).toBeGreaterThan(0);
  await remoteFocus(page, page.getByRole('button', { name: 'Start de quiz' }));
  await page.keyboard.press('Enter');
  for (const question of manifest.questions) {
    const choice = page.getByRole('button', { name: answerLabel(question, false), exact: true });
    await remoteFocus(page, choice);
    await page.keyboard.press('Enter');
    const next = page.getByRole('button', { name: /Volgende vraag|Bekijk het resultaat/ });
    await expect(next).toBeFocused();
    // Feedback is also focusable and readable using only the remote.
    await page.keyboard.press('ArrowUp');
    await expect(page.locator('.feedback')).toBeFocused();
    await remoteFocus(page, next);
    await page.keyboard.press('Enter');
  }
  await expect(page.getByRole('heading', { name: '0 van 8 goed' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Opnieuw spelen' })).toBeFocused();
  await page.screenshot({ path: testInfo.outputPath('remote-results.png') });
  await page.keyboard.press('Enter');
  await expect(page.getByRole('button', { name: 'Annuleren' })).toBeFocused();
  await page.keyboard.press('ArrowDown');
  await expect(page.getByRole('button', { name: 'Bevestigen' })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.locator('.poem')).toBeFocused();
});

test('remote focus reaches setup input, image-only controls and confirmation without escaping', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('button', { name: 'Voorbeeld spelen' })).toBeFocused();
  await page.keyboard.press('ArrowUp');
  await expect(page.getByRole('button', { name: 'Inhoud laden', exact: true })).toBeFocused();
  await page.keyboard.press('ArrowUp');
  await expect(page.getByLabel('URL van manifest.json')).toBeFocused();
  await page.keyboard.press('ArrowDown');
  await page.keyboard.press('ArrowDown');
  await page.keyboard.press('Enter');
  await expect(page.locator('.poem')).toBeFocused();
  await remoteFocus(page, page.getByRole('button', { name: 'Alleen beeld' }), 'ArrowUp');
  await page.keyboard.press('Enter');
  await expect(page.getByRole('button', { name: 'Toon quiz' })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.locator('.poem')).toBeFocused();
  await page.keyboard.press('Escape');
  await expect(page.getByRole('dialog')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Annuleren' })).toBeFocused();
  await page.keyboard.press('ArrowUp');
  await expect(page.getByRole('button', { name: 'Annuleren' })).toBeFocused();
  await page.keyboard.press('Tab');
  await page.keyboard.press('Tab');
  await expect(page.getByRole('button', { name: 'Annuleren' })).toBeFocused();
  await page.keyboard.press('Escape');
  await expect(page.getByRole('dialog')).toHaveCount(0);
  await expect(page.locator('.poem')).toBeFocused();
});
