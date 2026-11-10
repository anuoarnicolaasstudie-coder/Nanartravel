// Soft contact shadow under a model, after three.js's webgl_shadow_contact example: the model's depth seen from
// below the ground, blurred twice, laid on a plane. Darkest where the vehicle touches the ground.
import * as THREE from 'three';
import { HorizontalBlurShader } from 'three/addons/shaders/HorizontalBlurShader.js';
import { VerticalBlurShader } from 'three/addons/shaders/VerticalBlurShader.js';

export class ContactShadow {
  constructor(renderer, scene, width, depth, reach, center) {
    this.renderer = renderer;
    this.scene = scene;
    this.rt = new THREE.WebGLRenderTarget(1024, 1024);
    this.rtBlur = new THREE.WebGLRenderTarget(1024, 1024);
    this.rt.texture.generateMipmaps = this.rtBlur.texture.generateMipmaps = false;
    this.group = new THREE.Group();
    this.group.position.set(center.x, 0.001, center.z);
    scene.add(this.group);
    const plane = new THREE.PlaneGeometry(width, depth).rotateX(Math.PI / 2);
    this.plane = new THREE.Mesh(plane, new THREE.MeshBasicMaterial({
      map: this.rt.texture, opacity: 0.85, transparent: true, depthWrite: false,
    }));
    this.plane.renderOrder = 1;
    this.plane.scale.y = -1;
    this.group.add(this.plane);
    this.blurPlane = new THREE.Mesh(plane);
    this.blurPlane.visible = false;
    this.group.add(this.blurPlane);
    this.camera = new THREE.OrthographicCamera(-width / 2, width / 2, depth / 2, -depth / 2, 0, reach);
    this.camera.rotation.x = Math.PI / 2;
    this.group.add(this.camera);
    this.depth = new THREE.MeshDepthMaterial();
    this.depth.onBeforeCompile = (shader) => {
      shader.fragmentShader = shader.fragmentShader.replace(
        'gl_FragColor = vec4( vec3( 1.0 - fragCoordZ ), opacity );',
        'gl_FragColor = vec4( vec3( 0.0 ), ( 1.0 - fragCoordZ ) * 1.6 );',
      );
    };
    this.depth.depthTest = this.depth.depthWrite = false;
    this.h = new THREE.ShaderMaterial(HorizontalBlurShader);
    this.v = new THREE.ShaderMaterial(VerticalBlurShader);
    this.h.depthTest = this.v.depthTest = false;
  }

  blur(amount) {
    this.blurPlane.visible = true;
    this.blurPlane.material = this.h;
    this.h.uniforms.tDiffuse.value = this.rt.texture;
    this.h.uniforms.h.value = amount / 256;
    this.renderer.setRenderTarget(this.rtBlur);
    this.renderer.render(this.blurPlane, this.camera);
    this.blurPlane.material = this.v;
    this.v.uniforms.tDiffuse.value = this.rtBlur.texture;
    this.v.uniforms.v.value = amount / 256;
    this.renderer.setRenderTarget(this.rt);
    this.renderer.render(this.blurPlane, this.camera);
    this.blurPlane.visible = false;
  }

  update(softness = 3) {
    const alpha = this.renderer.getClearAlpha();
    this.plane.visible = false;
    this.scene.overrideMaterial = this.depth;
    this.renderer.setClearAlpha(0);
    this.renderer.setRenderTarget(this.rt);
    this.renderer.clear();
    this.renderer.render(this.scene, this.camera);
    this.scene.overrideMaterial = null;
    this.blur(softness);
    this.blur(softness * 0.4);
    this.renderer.setRenderTarget(null);
    this.renderer.setClearAlpha(alpha);
    this.plane.visible = true;
  }
}
