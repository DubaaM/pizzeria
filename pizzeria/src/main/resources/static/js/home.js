async function startPizzaScene() {
    const [THREE, { GLTFLoader }, { RoomEnvironment }] = await Promise.all([
        import('three'),
        import('three/addons/loaders/GLTFLoader.js'),
        import('three/addons/environments/RoomEnvironment.js')
    ]);
    const stage = document.getElementById('pizza-stage');
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
    const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
    renderer.setClearColor(0x000000, 0);
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.toneMapping = THREE.NeutralToneMapping;
    renderer.toneMappingExposure = 0.85;
    stage.appendChild(renderer.domElement);

    const scene = new THREE.Scene();
    const camera = new THREE.OrthographicCamera(-1, 1, 1, -1, 0.1, 100);
    camera.position.set(0, 0, 10);
    const environment = new RoomEnvironment();
    const pmrem = new THREE.PMREMGenerator(renderer);
    const environmentMap = pmrem.fromScene(environment);
    scene.environment = environmentMap.texture;
    scene.environmentIntensity = 0.3;
    environment.dispose();
    pmrem.dispose();

    const key = new THREE.DirectionalLight(0xffdfb8, 0.9);
    key.position.set(-4, 6, 6);
    scene.add(key);
    const fill = new THREE.HemisphereLight(0xfff0df, 0x403128, 0.6);
    scene.add(fill);
    const rim = new THREE.DirectionalLight(0xffad6b, 0.35);
    rim.position.set(3, 3, -5);
    scene.add(rim);

    const loader = new GLTFLoader();
    const failed = new Set();
    const base = document.body.dataset.modelBase;
    const models = Array.from({ length: 7 }, (_, index) => `pizza${index + 1}.glb`);
    let current = null;
    let next = null;
    let nextLoading = false;
    let transition = null;
    let elapsed = 0;
    let lastFrame = null;
    let frame = null;
    const tiltAngle = THREE.MathUtils.degToRad(50);
    let viewWidth = 2;

    function resize() {
        const width = Math.max(stage.clientWidth, 1);
        const height = Math.max(stage.clientHeight, 1);
        const aspect = width / height;
        const models = [current, transition && transition.incoming].filter(Boolean);
        const radius = Math.max(1.3, ...models.map((model) => model.radius));
        const halfHeight = Math.max(1, ...models.map((model) => model.halfHeight));
        const widthFraction = window.innerWidth <= 700 ? 0.9 : 0.86;
        const visibleHeight = Math.max(2 * radius / (widthFraction * aspect), 2 * halfHeight / 0.96);
        viewWidth = visibleHeight * aspect;
        camera.left = -viewWidth / 2;
        camera.right = viewWidth / 2;
        camera.top = visibleHeight / 2;
        camera.bottom = -visibleHeight / 2;
        camera.updateProjectionMatrix();
        renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
        renderer.setSize(width, height, false);
        positionTransition();
        renderer.render(scene, camera);
    }

    function positionTransition() {
        if (!transition) return;
        const progress = Math.min(transition.time / 1.2, 1);
        const ease = progress * progress * (3 - 2 * progress);
        current.tilt.position.x = -(viewWidth / 2 + current.radius + 0.1) * ease;
        transition.incoming.tilt.position.x = (viewWidth / 2 + transition.incoming.radius + 0.1) * (1 - ease);
    }

    function prepare(gltf, index) {
        const configuredMaterials = new Set();
        const discardedTextures = new Set();
        const usedTextures = new Set();
        const anisotropy = renderer.capabilities.getMaxAnisotropy();
        gltf.scene.traverse((child) => {
            if (!child.isMesh) return;
            const materials = Array.isArray(child.material) ? child.material : [child.material];
            materials.forEach((material) => {
                if (!material || configuredMaterials.has(material)) return;
                configuredMaterials.add(material);
                const maps = Object.fromEntries(Object.entries(material)
                    .filter(([, value]) => value && value.isTexture));
                console.log(`${models[index]} material`, {
                    name: material.name,
                    maps,
                    metalness: material.metalness,
                    roughness: material.roughness
                });
                [material.metalnessMap, material.roughnessMap, material.aoMap]
                    .filter(Boolean).forEach((texture) => discardedTextures.add(texture));
                material.metalness = 0;
                material.metalnessMap = null;
                material.roughness = 0.8;
                material.roughnessMap = null;
                material.aoMap = null;
                material.side = THREE.DoubleSide;
                if (material.normalMap && material.normalScale) material.normalScale.set(0.3, 0.3);
                Object.values(material).forEach((value) => {
                    if (value && value.isTexture) {
                        usedTextures.add(value);
                        value.anisotropy = anisotropy;
                        value.needsUpdate = true;
                    }
                });
                material.needsUpdate = true;
            });
        });
        discardedTextures.forEach((texture) => { if (!usedTextures.has(texture)) texture.dispose(); });

        const object = gltf.scene;
        object.updateMatrixWorld(true);
        const box = new THREE.Box3().setFromObject(object);
        const size = box.getSize(new THREE.Vector3());
        const extent = Math.max(size.x, size.y, size.z);
        if (!Number.isFinite(extent) || extent <= 0) throw new Error('Model has no visible geometry');
        const center = box.getCenter(new THREE.Vector3());
        object.position.sub(center);
        const scale = 2.6 / extent;
        object.position.multiplyScalar(scale);
        object.scale.multiplyScalar(scale);
        object.updateMatrixWorld(true);
        let radius = 0;
        let vertical = 0;
        const vertex = new THREE.Vector3();
        object.traverse((child) => {
            const positions = child.isMesh && child.geometry.attributes.position;
            if (!positions) return;
            for (let i = 0; i < positions.count; i++) {
                vertex.fromBufferAttribute(positions, i).applyMatrix4(child.matrixWorld);
                radius = Math.max(radius, Math.hypot(vertex.x, vertex.z));
                vertical = Math.max(vertical, Math.abs(vertex.y));
            }
        });
        if (!Number.isFinite(radius) || radius <= 0) throw new Error('Model has no visible geometry');
        radius *= 1.02;
        const halfHeight = (radius * Math.sin(tiltAngle) + vertical * Math.cos(tiltAngle)) * 1.02;
        const spinner = new THREE.Group();
        spinner.add(object);
        const tilt = new THREE.Group();
        tilt.rotation.x = tiltAngle;
        tilt.add(spinner);
        return { index, tilt, spinner, object, radius, halfHeight };
    }

    function dispose(model) {
        scene.remove(model.tilt);
        const textures = new Set();
        model.object.traverse((child) => {
            if (!child.isMesh) return;
            child.geometry.dispose();
            const materials = Array.isArray(child.material) ? child.material : [child.material];
            materials.forEach((material) => {
                Object.values(material).forEach((value) => { if (value && value.isTexture) textures.add(value); });
                material.dispose();
            });
        });
        textures.forEach((texture) => texture.dispose());
    }

    async function findNext(after, excludeCurrent) {
        for (let offset = 1; offset <= models.length; offset++) {
            const index = (after + offset) % models.length;
            if (failed.has(index) || (excludeCurrent && current && index === current.index)) continue;
            try {
                const gltf = await loader.loadAsync(`${base}${models[index]}`);
                return prepare(gltf, index);
            } catch (error) {
                failed.add(index);
                console.error(`Could not load ${models[index]}`, error);
            }
        }
        return null;
    }

    async function preload() {
        if (nextLoading || next || !current || reducedMotion.matches) return;
        nextLoading = true;
        next = await findNext(current.index, true);
        nextLoading = false;
    }

    function animate(time) {
        frame = null;
        if (document.hidden || reducedMotion.matches) return;
        const delta = lastFrame === null ? 0 : Math.min((time - lastFrame) / 1000, 0.1);
        lastFrame = time;
        if (current) {
            elapsed += delta;
            if (!transition) {
                current.spinner.rotation.y += delta * 0.24;
                if (elapsed >= 6 && next) {
                    elapsed = 0;
                    transition = { time: 0, incoming: next };
                    next = null;
                    scene.add(transition.incoming.tilt);
                    resize();
                }
            } else {
                transition.time += delta;
                const progress = Math.min(transition.time / 1.2, 1);
                const extraSpin = Math.sin(progress * Math.PI) * 1.2;
                current.spinner.rotation.y += delta * (0.24 + extraSpin);
                transition.incoming.spinner.rotation.y += delta * (0.24 + extraSpin);
                positionTransition();
                if (progress === 1) {
                    dispose(current);
                    current = transition.incoming;
                    transition = null;
                    resize();
                    preload();
                }
            }
        }
        renderer.render(scene, camera);
        frame = requestAnimationFrame(animate);
    }

    function updateAnimation() {
        if (frame !== null) cancelAnimationFrame(frame);
        frame = null;
        lastFrame = null;
        if (!document.hidden && !reducedMotion.matches) {
            preload();
            frame = requestAnimationFrame(animate);
        } else if (!document.hidden) {
            if (transition) {
                dispose(transition.incoming);
                transition = null;
            }
            if (current) {
                current.tilt.position.x = 0;
                resize();
            }
            renderer.render(scene, camera);
        }
    }

    window.addEventListener('resize', resize);
    document.addEventListener('visibilitychange', updateAnimation);
    reducedMotion.addEventListener('change', updateAnimation);
    resize();
    current = await findNext(-1, false);
    if (!current) {
        renderer.domElement.remove();
        renderer.dispose();
        environmentMap.dispose();
        return;
    }
    scene.add(current.tilt);
    resize();
    stage.classList.add('is-ready');
    // The picture under the canvas is shown again whenever the browser takes the 3D context away.
    renderer.domElement.addEventListener('webglcontextlost', () => stage.classList.remove('is-ready'));
    renderer.domElement.addEventListener('webglcontextrestored', () => stage.classList.add('is-ready'));
    renderer.render(scene, camera);
    updateAnimation();
}

startPizzaScene().catch((error) => console.error('Could not start the pizza scene', error));
