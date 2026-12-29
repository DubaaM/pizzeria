'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const source = fs.readFileSync(path.join(__dirname, '..', '..', 'main', 'resources', 'static', 'js', 'home.js'), 'utf8')
    .replace("import('three')", 'Promise.resolve(__THREE)')
    .replace("import('three/addons/loaders/GLTFLoader.js')", 'Promise.resolve({ GLTFLoader: __GLTFLoader })')
    .replace("import('three/addons/environments/RoomEnvironment.js')", 'Promise.resolve({ RoomEnvironment: __RoomEnvironment })');

function setup(reduce = false, noWebgl = false) {
    const listeners = {};
    const visibility = {};
    const requests = [];
    const errors = [];
    const measured = [];
    const frames = new Map();
    const rendererSettings = {};
    const canvas = { removed: false, remove() { this.removed = true; },
        addEventListener(name, callback) { this[name] = callback; } };
    let frameId = 0;
    const stage = { clientWidth: 400, clientHeight: 400,
        classList: { add(name) { this[name] = true; }, remove(name) { this[name] = false; } }, appendChild() {} };
    const motion = { matches: reduce, addEventListener(name, callback) { this[name] = callback; } };
    const window = {
        devicePixelRatio: 3,
        addEventListener(name, callback) { listeners[name] = callback; },
        matchMedia() { return motion; }
    };
    const document = { hidden: false, body: { dataset: { modelBase: '/models/' } },
        getElementById(id) { return id === 'pizza-stage' ? stage : null; },
        addEventListener(name, callback) { visibility[name] = callback; } };
    class Group {
        constructor() { this.rotation = { x: 0, y: 0 }; this.position = { x: 0 }; }
        add() {}
        remove() {}
    }
    class Vector3 {
        sub() { return this; }
        multiplyScalar() { return this; }
        fromBufferAttribute() { this.x = 1; this.y = 0; this.z = 0; return this; }
        applyMatrix4() { return this; }
    }
    class Box3 {
        setFromObject(object) { measured.push(object); return this; }
        getSize() { return { x: 2, y: 1, z: 2 }; }
        getCenter() { return new Vector3(); }
    }
    class Renderer {
        constructor(options) { if (noWebgl) throw new Error('no WebGL'); rendererSettings.options = options; this.domElement = canvas; this.capabilities = { getMaxAnisotropy() { return 16; } }; }
        setClearColor(color, alpha) { rendererSettings.clearColor = color; rendererSettings.clearAlpha = alpha; }
        setPixelRatio(value) { assert.ok(value <= 2); }
        setSize() {}
        render() {}
        dispose() {}
    }
    class Camera {
        constructor() { this.fov = 35; this.position = { set() {} }; }
        updateProjectionMatrix() {}
    }
    class Light { constructor() { this.position = { set() {} }; } }
    class GLTFLoader { loadAsync(url) {
        return new Promise((resolve, reject) => requests.push({ url, resolve, reject }));
    } }
    class RoomEnvironment { dispose() {} }
    class PMREMGenerator { fromScene() { return { texture: {}, dispose() {} }; } dispose() {} }
    const THREE = {
        WebGLRenderer: Renderer, Scene: Group, Group, Vector3, Box3,
        OrthographicCamera: Camera, DirectionalLight: Light, HemisphereLight: Light, DoubleSide: 2,
        PMREMGenerator, MathUtils: { degToRad: (value) => value * Math.PI / 180 }
    };
    const context = {
        window, document, __THREE: THREE, __GLTFLoader: GLTFLoader, __RoomEnvironment: RoomEnvironment,
        console: { log() {}, error(...args) { errors.push(args); } },
        requestAnimationFrame(callback) { const id = ++frameId; frames.set(id, callback); return id; },
        cancelAnimationFrame(id) { frames.delete(id); }
    };
    vm.runInNewContext(source, context);
    const model = () => ({ scene: {
        name: 'scene', position: new Vector3(), scale: { multiplyScalar() {} }, isMesh: true,
        geometry: { attributes: { position: { count: 1 } }, dispose() {} },
        material: { name: 'pizza', dispose() {} },
        updateMatrixWorld() {}, traverse(callback) { callback(this); }
    } });
    const flush = () => new Promise((resolve) => setImmediate(resolve));
    return { listeners, visibility, requests, errors, frames, rendererSettings, motion, document, model, stage, measured, canvas, flush };
}

test('renders the pizza scene with a transparent background', async () => {
    const env = setup(true);
    await env.flush();
    assert.equal(env.rendererSettings.options.alpha, true);
    assert.equal(env.rendererSettings.clearAlpha, 0);
});

test('keeps the fallback picture when WebGL or every model fails', async () => {
    const unsupported = setup(false, true);
    await unsupported.flush();
    assert.notEqual(unsupported.stage.classList['is-ready'], true);
    assert.equal(unsupported.errors.length, 1);

    const env = setup();
    for (let index = 0; index < 7; index++) {
        await env.flush();
        env.requests[index].reject(new Error('missing'));
    }
    await env.flush();
    assert.notEqual(env.stage.classList['is-ready'], true);
    assert.equal(env.canvas.removed, true);
    assert.equal(env.frames.size, 0);
});

test('returns to the fallback picture while the 3D context is lost', async () => {
    const env = setup(true);
    await env.flush();
    env.requests[0].resolve(env.model());
    await env.flush();
    env.canvas.webglcontextlost();
    assert.equal(env.stage.classList['is-ready'], false);
    env.canvas.webglcontextrestored();
    assert.equal(env.stage.classList['is-ready'], true);
});

test('loads one model first, preloads only the next, skips failures, and pauses in background', async () => {
    const env = setup();
    await env.flush();
    assert.equal(env.errors.length, 0, String(env.errors[0]));
    assert.deepEqual(env.requests.map((request) => request.url), ['/models/pizza1.glb']);
    env.requests[0].resolve(env.model());
    await env.flush();
    assert.equal(env.stage.classList['is-ready'], true);
    assert.deepEqual(env.requests.map((request) => request.url), ['/models/pizza1.glb', '/models/pizza2.glb']);
    env.requests[1].reject(new Error('missing'));
    await env.flush();
    assert.equal(env.errors.length, 1);
    assert.equal(env.requests[2].url, '/models/pizza3.glb');
    env.requests[2].resolve(env.model());
    await env.flush();
    assert.equal(env.requests.length, 3);
    assert.equal(env.frames.size, 1);
    env.document.hidden = true;
    env.visibility.visibilitychange();
    assert.equal(env.frames.size, 0);
    env.document.hidden = false;
    env.visibility.visibilitychange();
    assert.equal(env.frames.size, 1);
});

test('reduced motion loads and displays one still model without scheduling animation', async () => {
    const env = setup(true);
    await env.flush();
    assert.equal(env.errors.length, 0, String(env.errors[0]));
    env.requests[0].resolve(env.model());
    await env.flush();
    assert.equal(env.stage.classList['is-ready'], true);
    assert.equal(env.requests.length, 1);
    assert.equal(env.frames.size, 0);
});

test('switches after six seconds and only then begins preloading another model', async () => {
    const env = setup();
    await env.flush();
    env.requests[0].resolve(env.model());
    await env.flush();
    env.requests[1].resolve(env.model());
    await env.flush();
    const tick = (time) => {
        const [id, callback] = env.frames.entries().next().value;
        env.frames.delete(id);
        callback(time);
    };
    for (let time = 0; time <= 6000; time += 100) tick(time);
    assert.equal(env.requests.length, 2);
    for (let time = 6100; time <= 7700; time += 100) tick(time);
    await env.flush();
    assert.equal(env.requests.length, 3);
    assert.equal(env.requests[2].url, '/models/pizza3.glb');
});

test('measures the whole scene and preserves its lit material and color texture', async () => {
    const env = setup(true);
    await env.flush();
    const model = env.model();
    const scene = model.scene;
    const material = scene.material;
    const texture = { isTexture: true };
    material.map = texture;
    env.requests[0].resolve(model);
    await env.flush();
    assert.equal(env.measured[0], scene);
    assert.equal(scene.material, material);
    assert.equal(material.map, texture);
    assert.equal(material.metalness, 0);
    assert.equal(material.roughness, 0.8);
    assert.equal(material.side, 2);
    assert.equal(texture.anisotropy, 16);
});

test('cycles through available models and skips missing sixth and seventh files', async () => {
    const env = setup();
    await env.flush();
    let time = 0;
    for (let index = 0; index < 5; index++) {
        assert.equal(env.requests[index].url, `/models/pizza${index + 1}.glb`);
        env.requests[index].resolve(env.model());
        await env.flush();
        if (index === 0) continue;
        const target = env.requests.length + 1;
        while (env.requests.length < target) {
            const [id, callback] = env.frames.entries().next().value;
            env.frames.delete(id);
            callback(time);
            time += 100;
        }
        await env.flush();
    }
    env.requests[5].reject(new Error('missing'));
    await env.flush();
    assert.equal(env.requests[6].url, '/models/pizza7.glb');
    env.requests[6].reject(new Error('missing'));
    await env.flush();
    assert.equal(env.requests[7].url, '/models/pizza1.glb');
    assert.match(env.errors[0][0], /pizza6\.glb/);
    assert.match(env.errors[1][0], /pizza7\.glb/);
});
