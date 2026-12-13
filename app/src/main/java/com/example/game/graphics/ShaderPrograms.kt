package com.example.game.graphics

import android.opengl.GLES30
import android.util.Log

object ShaderCompiler {
    fun compileProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES30.glDeleteShader(vs)
            if (fs != 0) GLES30.glDeleteShader(fs)
            return 0
        }
        val prog = GLES30.glCreateProgram()
        if (prog == 0) {
            GLES30.glDeleteShader(vs)
            GLES30.glDeleteShader(fs)
            return 0
        }
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)

        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (status[0] == 0) {
            Log.e("ShaderCompiler", "Link error: ${GLES30.glGetProgramInfoLog(prog)}")
            GLES30.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) return 0
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("ShaderCompiler", "Shader error ($type): ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }
}

object ShrineShaders {

    val SHADOW_VERTEX = """#version 300 es
        precision highp float;
        layout(location = 0) in vec3 aPosition;
        uniform mat4 uModel;
        uniform mat4 uLightViewProj;
        void main() {
            gl_Position = uLightViewProj * uModel * vec4(aPosition, 1.0);
        }
    """.trimIndent()

    val SHADOW_FRAGMENT = """#version 300 es
        precision mediump float;
        out vec4 fragColor;
        void main() {
            fragColor = vec4(1.0);
        }
    """.trimIndent()

    val PBR_VERTEX = """#version 300 es
        precision highp float;

        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aTexCoord;
        layout(location = 3) in float aMaterialId;

        uniform mat4 uModel;
        uniform mat4 uViewProj;
        uniform mat4 uLightViewProj;
        uniform mat3 uNormalMat;
        uniform float uTime;
        uniform float uWindPhase;
        uniform float uFlipY;

        out vec3 vWorldPos;
        out vec3 vNormal;
        out vec2 vTexCoord;
        out float vMaterialId;
        out vec4 vClipPos;
        out vec4 vLightClipPos;

        void main() {
            vec4 worldPos = uModel * vec4(aPosition, 1.0);

            // Real-time vertex wind sway for pine/sakura canopies & bamboo stalks
            if ((aMaterialId > 3.5 && aMaterialId < 5.5) || (aMaterialId > 20.5 && aMaterialId < 21.5)) {
                float hFactor = clamp(aPosition.y / 6.5, 0.0, 1.0);
                float sway = sin(uTime * 1.9 + uWindPhase + worldPos.x * 0.45 + worldPos.z * 0.35) * 0.16
                           + cos(uTime * 3.1 + uWindPhase * 1.7 + aPosition.y * 0.6) * 0.06;
                worldPos.x += sway * hFactor * hFactor;
                worldPos.z += sway * 0.6 * hFactor * hFactor;
            }

            if (uFlipY > 0.5) {
                worldPos.y = -worldPos.y;
            }

            vWorldPos = worldPos.xyz;
            vNormal = normalize(uNormalMat * aNormal);
            if (uFlipY > 0.5) {
                vNormal.y = -vNormal.y;
            }
            vTexCoord = aTexCoord;
            vMaterialId = aMaterialId;

            vec4 clip = uViewProj * worldPos;
            vClipPos = clip;
            vLightClipPos = uLightViewProj * worldPos;
            gl_Position = clip;
        }
    """.trimIndent()

    val PBR_FRAGMENT = """#version 300 es
        precision highp float;

        in vec3 vWorldPos;
        in vec3 vNormal;
        in vec2 vTexCoord;
        in float vMaterialId;
        in vec4 vClipPos;
        in vec4 vLightClipPos;

        uniform vec3 uCameraPos;
        uniform float uTime;
        uniform float uIsReflectionPass;
        uniform float uKatanaEmissive;
        uniform float uChapterMode;
        uniform float uSkyFlash;
        uniform float uShadowsEnabled;
        uniform float uAfterimageAlpha;
        uniform vec3 uArmorTint;
        uniform vec3 uScarfTint;
        uniform vec3 uCharacterPositions[3];
        uniform vec4 uLanternPos[4];
        uniform vec3 uLanternColor[4];
        uniform vec3 uClashPos;
        uniform vec3 uClashColor;

        uniform samplerCube uEnvProbe;
        uniform sampler2D uPlanarReflection;
        uniform sampler2D uShadowMap;

        out vec4 fragColor;

        const float PI = 3.14159265359;

        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float valueNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float distributionGGX(vec3 N, vec3 H, float roughness) {
            float a = roughness * roughness;
            float a2 = a * a;
            float NdotH = max(dot(N, H), 0.0);
            float denom = (NdotH * NdotH * (a2 - 1.0) + 1.0);
            return a2 / max(PI * denom * denom, 0.0001);
        }

        float geometrySchlickGGX(float NdotV, float roughness) {
            float r = roughness + 1.0;
            float k = (r * r) / 8.0;
            return NdotV / max(NdotV * (1.0 - k) + k, 0.0001);
        }

        float geometrySmith(vec3 N, vec3 V, vec3 L, float roughness) {
            return geometrySchlickGGX(max(dot(N, V), 0.0), roughness) *
                   geometrySchlickGGX(max(dot(N, L), 0.0), roughness);
        }

        vec3 fresnelSchlick(float cosTheta, vec3 F0) {
            return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
        }

        vec3 fresnelSchlickRoughness(float cosTheta, vec3 F0, float roughness) {
            return F0 + (max(vec3(1.0 - roughness), F0) - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
        }

        vec3 evalPbrLight(vec3 N, vec3 V, vec3 L, vec3 radiance, vec3 albedo, float metallic, float roughness, vec3 F0) {
            vec3 H = normalize(V + L);
            float NDF = distributionGGX(N, H, roughness);
            float G = geometrySmith(N, V, L, roughness);
            vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);

            vec3 numerator = NDF * G * F;
            float denominator = 4.0 * max(dot(N, V), 0.0) * max(dot(N, L), 0.0) + 0.0001;
            vec3 specular = numerator / denominator;

            vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
            float NdotL = max(dot(N, L), 0.0);
            return (kD * albedo / PI + specular) * radiance * NdotL;
        }

        float sampleShadowPCF(vec4 lightClip, vec3 N, vec3 L) {
            if (uShadowsEnabled < 0.5) return 1.0;
            vec3 projCoords = lightClip.xyz / max(lightClip.w, 0.0001);
            projCoords = projCoords * 0.5 + 0.5;
            if (projCoords.z > 0.999 || projCoords.x < 0.01 || projCoords.x > 0.99 || projCoords.y < 0.01 || projCoords.y > 0.99) {
                return 1.0;
            }
            float bias = max(0.0032 * (1.0 - dot(N, L)), 0.0011);
            float shadow = 0.0;
            float texel = 1.0 / 1024.0;
            for (int x = -1; x <= 1; x += 2) {
                for (int y = -1; y <= 1; y += 2) {
                    float depth = texture(uShadowMap, projCoords.xy + vec2(float(x), float(y)) * texel).r;
                    shadow += (projCoords.z - bias > depth) ? 0.35 : 1.0;
                }
            }
            return shadow * 0.25;
        }

        vec3 acesFilmic(vec3 x) {
            float a = 2.51;
            float b = 0.03;
            float c = 2.43;
            float d = 0.59;
            float e = 0.14;
            return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
        }

        void main() {
            if (uIsReflectionPass > 0.5 && vWorldPos.y > 0.02) {
                discard;
            }

            // Ghostly afterimage pass for Perfect Step-Dodge
            if (uAfterimageAlpha > 0.01) {
                vec3 N0 = normalize(vNormal);
                vec3 V0 = normalize(uCameraPos - vWorldPos);
                float fresRim = pow(1.0 - max(dot(N0, V0), 0.0), 1.8);
                vec3 ghost = mix(vec3(0.08, 0.22, 0.34), vec3(0.35, 0.92, 1.0), fresRim);
                fragColor = vec4(ghost * 1.4, uAfterimageAlpha * (0.35 + 0.65 * fresRim));
                return;
            }

            int matId = int(vMaterialId + 0.5);
            vec3 N = normalize(vNormal);
            vec3 V = normalize(uCameraPos - vWorldPos);

            vec3 albedo = vec3(0.25);
            float metallic = 0.0;
            float roughness = 0.6;
            vec3 emissive = vec3(0.0);
            float puddleMask = 0.0;

            if (matId == 0) {
                // Forest path + moss + weathered shrine stepping stones at Y = 0 with wet puddles
                vec2 tileUV = vWorldPos.xz * 0.65;
                vec2 cell = fract(tileUV);
                vec2 edgeDist = min(cell, 1.0 - cell);
                float mortar = smoothstep(0.035, 0.075, min(edgeDist.x, edgeDist.y));
                float grain = valueNoise(vWorldPos.xz * 4.5);
                float pathMask = smoothstep(3.8, 1.6, abs(vWorldPos.x)) + smoothstep(6.2, 3.2, length(vWorldPos.xz));
                pathMask = clamp(pathMask, 0.0, 1.0);
                float puddleNoise = valueNoise(vWorldPos.xz * 0.34 + vec2(3.1, 7.4));
                float rainBoost = (uChapterMode > 1.5 && uChapterMode < 2.5) ? 0.38 : 0.0;
                puddleMask = clamp(smoothstep(0.45, 0.70, puddleNoise) + rainBoost, 0.0, 1.0) * mortar;

                float bumpX = valueNoise(vWorldPos.xz * 7.5 + vec2(0.05, 0.0)) - grain;
                float bumpZ = valueNoise(vWorldPos.xz * 7.5 + vec2(0.0, 0.05)) - grain;
                float ripple = sin(length(vWorldPos.xz) * 8.0 - uTime * 3.2) * 0.015 * puddleMask;
                N = normalize(N + vec3(bumpX * 0.28 + ripple, 0.0, bumpZ * 0.28 + ripple) * (1.0 - puddleMask * 0.75));

                vec3 mossEarth = mix(vec3(0.05, 0.085, 0.055), vec3(0.11, 0.145, 0.08), grain);
                vec3 dryStone = mix(vec3(0.11, 0.125, 0.15), vec3(0.18, 0.20, 0.23), grain);
                vec3 groundBase = mix(mossEarth, dryStone, pathMask * mortar);
                vec3 wetGround = groundBase * 0.52;
                albedo = mix(groundBase, wetGround, puddleMask);
                metallic = 0.04;
                roughness = mix(mix(0.84, 0.60, pathMask), 0.07, puddleMask);
            } else if (matId == 1) {
                float n = valueNoise(vWorldPos.xy * 3.2 + vWorldPos.zy * 2.1);
                float moss = smoothstep(0.58, 0.85, valueNoise(vWorldPos.xz * 2.0 + vec2(0.0, vWorldPos.y * 0.5))) * smoothstep(2.2, 0.2, vWorldPos.y);
                vec3 vermilion = mix(vec3(0.32, 0.055, 0.045), vec3(0.52, 0.09, 0.07), n);
                albedo = mix(vermilion, vec3(0.07, 0.12, 0.07), moss * 0.75);
                roughness = mix(0.46, 0.86, moss);
                N = normalize(N + vec3((n - 0.5) * 0.22, 0.0, (n - 0.5) * 0.22));
            } else if (matId == 2) {
                float n = valueNoise(vWorldPos.xz * 6.0 + vWorldPos.y * 4.0);
                albedo = mix(vec3(0.11, 0.12, 0.135), vec3(0.20, 0.21, 0.23), n);
                roughness = 0.78;
                N = normalize(N + vec3((n - 0.5) * 0.35, 0.0, (n - 0.5) * 0.35));
            } else if (matId == 3) {
                float bark = valueNoise(vec2(vTexCoord.x * 16.0, vWorldPos.y * 5.0));
                albedo = mix(vec3(0.07, 0.045, 0.04), vec3(0.14, 0.095, 0.08), bark);
                roughness = 0.90;
            } else if (matId == 4) {
                float n = valueNoise(vWorldPos.xz * 3.5);
                albedo = mix(vec3(0.03, 0.075, 0.055), vec3(0.07, 0.145, 0.095), n);
                roughness = 0.72;
            } else if (matId == 5) {
                float ring = smoothstep(0.05, 0.14, abs(fract(vWorldPos.y * 1.45) - 0.5));
                albedo = mix(vec3(0.08, 0.13, 0.07), vec3(0.14, 0.22, 0.11), ring);
                roughness = 0.42;
            } else if (matId == 6) {
                float rib = sin(vWorldPos.y * 55.0) * 0.5 + 0.5;
                vec3 baseCol = mix(uArmorTint * 0.65, uArmorTint * 1.45, rib);
                albedo = clamp(baseCol, vec3(0.03), vec3(0.85));
                metallic = 0.80;
                roughness = 0.30;
                N = normalize(N + vec3(0.0, (rib - 0.5) * 0.18, 0.0));
            } else if (matId == 7) {
                float weave = sin(vTexCoord.x * 95.0) * sin(vTexCoord.y * 28.0);
                albedo = mix(vec3(0.32, 0.25, 0.15), vec3(0.46, 0.37, 0.22), weave * 0.5 + 0.5);
                metallic = 0.0;
                roughness = 0.78;
                N = normalize(N + vec3(weave * 0.12, 0.0, weave * 0.12));
            } else if (matId == 8) {
                float thread = valueNoise(vTexCoord * 28.0);
                albedo = clamp(mix(uScarfTint * 0.72, uScarfTint * 1.25, thread), vec3(0.03), vec3(0.90));
                metallic = 0.02;
                roughness = 0.82;
            } else if (matId == 9) {
                albedo = vec3(0.76, 0.80, 0.86);
                metallic = 0.96;
                roughness = 0.14;
                emissive = vec3(1.8, 0.38, 0.12) * uKatanaEmissive;
            } else if (matId == 10) {
                float rib = sin(vWorldPos.y * 48.0) * 0.5 + 0.5;
                albedo = mix(vec3(0.11, 0.055, 0.05), vec3(0.22, 0.10, 0.08), rib);
                metallic = 0.86;
                roughness = 0.26;
            } else if (matId == 11) {
                albedo = vec3(0.86, 0.67, 0.28);
                metallic = 0.94;
                roughness = 0.20;
            } else if (matId == 12) {
                float flicker = 0.85 + 0.30 * sin(uTime * 14.0 + vWorldPos.x * 3.0);
                albedo = vec3(1.0, 0.65, 0.2);
                emissive = vec3(3.8, 1.55, 0.35) * flicker;
            } else if (matId == 13) {
                float crater = valueNoise(vNormal.xy * 5.0);
                if (uChapterMode > 3.5) {
                    float rim = pow(1.0 - abs(dot(N, V)), 2.2);
                    albedo = vec3(0.06, 0.02, 0.03);
                    emissive = mix(vec3(0.08, 0.01, 0.02), vec3(4.5, 0.55, 0.25), rim);
                } else {
                    albedo = vec3(0.92, 0.96, 1.0);
                    emissive = mix(vec3(1.6, 1.8, 2.2), vec3(2.2, 2.4, 2.8), crater);
                }
            } else if (matId == 14) {
                albedo = vec3(0.03, 0.04, 0.065);
                roughness = 0.95;
            } else if (matId == 16) {
                albedo = vec3(1.0, 0.45, 0.10);
                emissive = vec3(4.2, 1.45, 0.25);
            } else if (matId == 17) {
                albedo = vec3(0.55, 0.30, 1.0);
                emissive = vec3(2.2, 1.1, 4.6);
            } else if (matId == 18) {
                float pulse = 0.8 + 0.4 * sin(uTime * 28.0 + vWorldPos.x * 4.0);
                albedo = vec3(0.35, 0.92, 1.0);
                emissive = mix(vec3(0.45, 2.8, 4.8), vec3(3.4, 2.5, 0.6), fract(vTexCoord.x * 2.0)) * pulse;
            } else if (matId == 19) {
                albedo = vec3(1.0, 0.85, 0.32);
                emissive = vec3(4.2, 2.85, 0.68);
            } else if (matId == 20) {
                // Glowing crimson-amber eyes for Shadow Ninja & Warlord Oni mask
                albedo = vec3(1.0, 0.22, 0.08);
                emissive = vec3(4.8, 0.95, 0.18);
            } else if (matId == 21) {
                // Moonlit sakura blossom petals canopy
                float n = valueNoise(vWorldPos.xz * 4.5 + vWorldPos.y * 2.0);
                albedo = mix(vec3(0.52, 0.24, 0.34), vec3(0.95, 0.64, 0.78), n);
                roughness = 0.62;
                emissive = vec3(0.20, 0.08, 0.14) * (0.4 + 0.6 * n);
            } else {
                albedo = vec3(0.06, 0.065, 0.08);
                metallic = 0.35;
                roughness = 0.55;
            }

            vec3 F0 = mix(vec3(0.04), albedo, metallic);
            vec3 Lo = vec3(0.0);

            // 1. Directional Moonlight Key Light + Directional Shadow Map
            vec3 moonDir = normalize(vec3(-0.42, 0.72, -0.55));
            vec3 moonBase = vec3(0.66, 0.80, 1.08) * 2.55;
            if (uChapterMode > 2.5 && uChapterMode < 3.5) {
                moonBase = vec3(1.05, 0.62, 0.34) * 2.55;
            } else if (uChapterMode > 3.5) {
                moonBase = vec3(0.95, 0.32, 0.42) * 2.45;
            }
            vec3 moonRadiance = moonBase + vec3(0.75, 0.85, 1.2) * uSkyFlash * 2.2;
            float keyShadow = (uIsReflectionPass < 0.5) ? sampleShadowPCF(vLightClipPos, N, moonDir) : 1.0;
            Lo += evalPbrLight(N, V, moonDir, moonRadiance, albedo, metallic, roughness, F0) * keyShadow;

            // 2. Four Flickering Stone Lantern Point Lights
            for (int i = 0; i < 4; i++) {
                vec3 lVec = uLanternPos[i].xyz - vWorldPos;
                float distSq = dot(lVec, lVec);
                if (distSq < 180.0) {
                    float dist = sqrt(distSq);
                    vec3 L = lVec / max(dist, 0.001);
                    float atten = 1.0 / (1.0 + 0.18 * dist + 0.14 * distSq);
                    vec3 rad = uLanternColor[i] * atten * 4.2;
                    Lo += evalPbrLight(N, V, L, rad, albedo, metallic, roughness, F0);
                }
            }

            // 3. Dynamic Sword Clash / Deflect Spark Point Light
            if (dot(uClashColor, uClashColor) > 0.001) {
                vec3 cVec = uClashPos - vWorldPos;
                float cDistSq = dot(cVec, cVec);
                float cDist = sqrt(cDistSq);
                vec3 cL = cVec / max(cDist, 0.001);
                float cAtten = 1.0 / (1.0 + 0.25 * cDist + 0.35 * cDistSq);
                Lo += evalPbrLight(N, V, cL, uClashColor * cAtten * 6.5, albedo, metallic, roughness, F0);
            }

            // 4. PMREM Environment Cubemap Reflections & Diffuse IBL
            vec3 R = reflect(-V, N);
            float mip = roughness * 5.0;
            vec3 envSpec = textureLod(uEnvProbe, R, mip).rgb;
            vec3 envDiff = textureLod(uEnvProbe, N, 5.0).rgb;
            vec3 kS = fresnelSchlickRoughness(max(dot(N, V), 0.0), F0, roughness);
            vec3 kD = (1.0 - kS) * (1.0 - metallic);
            vec3 ambient = (kD * envDiff * albedo * 0.65 + envSpec * kS * 1.05);

            // Moonlight Fresnel Rim Lighting for Black Myth / RTX silhouette pop
            if (matId == 6 || matId == 8 || matId == 9 || matId == 10 || matId == 21) {
                float rim = pow(1.0 - max(dot(N, V), 0.0), 3.2);
                ambient += vec3(0.28, 0.42, 0.68) * rim * 0.55;
            }

            // 5. Real-time Planar Wet-Floor Reflections on puddles
            if (matId == 0 && uIsReflectionPass < 0.5 && puddleMask > 0.02) {
                vec2 ndc = vClipPos.xy / max(vClipPos.w, 0.0001);
                vec2 reflUV = ndc * 0.5 + 0.5;
                reflUV += N.xz * 0.045;
                reflUV = clamp(reflUV, vec2(0.01), vec2(0.99));
                vec3 planarCol = texture(uPlanarReflection, reflUV).rgb;
                float fres = pow(1.0 - max(dot(N, V), 0.0), 3.0);
                ambient = mix(ambient, planarCol * 1.15, puddleMask * (0.35 + 0.60 * fres));
            }

            // 6. Soft Character Contact Shadows on stone/forest ground
            if (matId == 0) {
                float shadow = 1.0;
                for (int c = 0; c < 3; c++) {
                    if (uCharacterPositions[c].y < -50.0) continue;
                    float d = length(vWorldPos.xz - uCharacterPositions[c].xz);
                    float yLift = clamp(uCharacterPositions[c].y, 0.0, 2.5);
                    float rShadow = 0.58 + yLift * 0.16;
                    shadow *= mix(0.26, 1.0, smoothstep(0.14, rShadow, d));
                }
                Lo *= shadow;
                ambient *= mix(0.42, 1.0, shadow);
            }

            vec3 hdrColor = ambient + Lo + emissive;

            // Exponential atmospheric night mist (skips moon disc)
            if (matId != 13) {
                float camDist = length(uCameraPos - vWorldPos);
                float fogAmount = 1.0 - exp(-camDist * 0.0185);
                fogAmount = clamp(fogAmount * (1.0 - clamp(vWorldPos.y * 0.04, 0.0, 0.65)), 0.0, 0.92);
                vec3 fogColor = vec3(0.045, 0.065, 0.11);
                hdrColor = mix(hdrColor, fogColor, fogAmount);
            }

            vec3 mapped = acesFilmic(hdrColor);
            mapped = pow(mapped, vec3(1.0 / 2.2));
            fragColor = vec4(mapped, 1.0);
        }
    """.trimIndent()

    /**
     * PBR shader for external GitHub `.glb` models (Katana, Sakura trees, custom character slots).
     */
    val GLB_VERTEX = """#version 300 es
        precision highp float;
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aTexCoord;
        layout(location = 3) in vec3 aBaseColor;
        layout(location = 4) in float aPackedRm;

        uniform mat4 uModel;
        uniform mat4 uViewProj;
        uniform mat4 uLightViewProj;
        uniform mat3 uNormalMat;
        uniform float uTime;
        uniform float uWindSway;

        out vec3 vWorldPos;
        out vec3 vNormal;
        out vec2 vTexCoord;
        out vec3 vBaseColor;
        out float vPackedRm;
        out vec4 vLightClipPos;

        void main() {
            vec4 wp = uModel * vec4(aPosition, 1.0);
            if (uWindSway > 0.5) {
                float h = clamp(wp.y / 6.0, 0.0, 1.0);
                wp.x += sin(uTime * 1.8 + wp.x * 0.4 + wp.z * 0.3) * 0.14 * h * h;
            }
            vWorldPos = wp.xyz;
            vNormal = normalize(uNormalMat * aNormal);
            vTexCoord = aTexCoord;
            vBaseColor = aBaseColor;
            vPackedRm = aPackedRm;
            vLightClipPos = uLightViewProj * wp;
            gl_Position = uViewProj * wp;
        }
    """.trimIndent()

    val GLB_FRAGMENT = """#version 300 es
        precision highp float;
        in vec3 vWorldPos;
        in vec3 vNormal;
        in vec2 vTexCoord;
        in vec3 vBaseColor;
        in float vPackedRm;
        in vec4 vLightClipPos;

        uniform vec3 uCameraPos;
        uniform float uHasBaseTex;
        uniform float uKatanaEmissive;
        uniform float uShadowsEnabled;
        uniform vec4 uLanternPos[4];
        uniform vec3 uLanternColor[4];
        uniform sampler2D uBaseTex;
        uniform samplerCube uEnvProbe;
        uniform sampler2D uShadowMap;

        out vec4 fragColor;

        const float PI = 3.14159265359;

        vec3 acesFilmic(vec3 x) {
            return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
        }

        void main() {
            vec3 N = normalize(vNormal);
            vec3 V = normalize(uCameraPos - vWorldPos);
            vec3 albedo = vBaseColor;
            if (uHasBaseTex > 0.5) {
                vec4 tex = texture(uBaseTex, vTexCoord);
                if (tex.a < 0.25) discard;
                albedo *= pow(tex.rgb, vec3(2.2));
            }
            float metallic = floor(vPackedRm) * 0.01;
            float roughness = clamp(fract(vPackedRm), 0.08, 0.98);
            vec3 F0 = mix(vec3(0.04), albedo, metallic);

            vec3 moonDir = normalize(vec3(-0.42, 0.72, -0.55));
            float NdotL = max(dot(N, moonDir), 0.0);
            vec3 H = normalize(V + moonDir);
            float specPow = mix(96.0, 8.0, roughness);
            float spec = pow(max(dot(N, H), 0.0), specPow) * (0.25 + metallic * 0.85);
            vec3 F = F0 + (1.0 - F0) * pow(clamp(1.0 - max(dot(H, V), 0.0), 0.0, 1.0), 5.0);
            vec3 moonCol = vec3(0.68, 0.82, 1.12) * 2.2;
            vec3 Lo = ((1.0 - metallic) * albedo / PI + F * spec) * moonCol * NdotL;

            for (int i = 0; i < 4; i++) {
                vec3 lVec = uLanternPos[i].xyz - vWorldPos;
                float d2 = dot(lVec, lVec);
                if (d2 < 140.0) {
                    float d = sqrt(d2);
                    vec3 L = lVec / max(d, 0.001);
                    float atten = 1.0 / (1.0 + 0.2 * d + 0.16 * d2);
                    Lo += (albedo / PI) * uLanternColor[i] * atten * 3.4 * max(dot(N, L), 0.0);
                }
            }

            vec3 R = reflect(-V, N);
            vec3 envSpec = textureLod(uEnvProbe, R, roughness * 5.0).rgb;
            vec3 envDiff = textureLod(uEnvProbe, N, 5.0).rgb;
            float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0);
            vec3 ambient = envDiff * albedo * 0.65 * (1.0 - metallic) + envSpec * F0 * 1.1 + vec3(0.24, 0.36, 0.62) * rim * 0.45;
            vec3 emissive = vec3(1.6, 0.35, 0.12) * uKatanaEmissive;

            vec3 hdr = ambient + Lo + emissive;
            float camDist = length(uCameraPos - vWorldPos);
            float fog = clamp(1.0 - exp(-camDist * 0.0185), 0.0, 0.90);
            hdr = mix(hdr, vec3(0.045, 0.065, 0.11), fog);

            vec3 mapped = pow(acesFilmic(hdr), vec3(1.0 / 2.2));
            fragColor = vec4(mapped, 1.0);
        }
    """.trimIndent()

    /**
     * GPU-instanced swaying grass shader at Y = 0 with character trampling/parting interaction.
     */
    val GRASS_VERTEX = """#version 300 es
        precision highp float;
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in float aBladeHeightFrac;
        layout(location = 2) in vec4 aInstanceData; // x, z, scale, phase

        uniform mat4 uViewProj;
        uniform float uTime;
        uniform vec3 uCharacterPositions[3];

        out float vHeightFrac;
        out vec3 vWorldPos;

        void main() {
            vec3 wp = vec3(
                aInstanceData.x + aPosition.x * aInstanceData.z,
                aPosition.y * aInstanceData.z,
                aInstanceData.z * aPosition.z + aInstanceData.y
            );
            float bend = aBladeHeightFrac * aBladeHeightFrac;
            float gust = sin(uTime * 2.5 + aInstanceData.w + wp.x * 0.6 + wp.z * 0.5) * 0.18
                       + cos(uTime * 4.2 + aInstanceData.w * 1.3) * 0.05;
            wp.x += gust * bend;
            wp.z += gust * 0.55 * bend;

            // Interactive parting away from feet of Ronin & enemies
            for (int c = 0; c < 3; c++) {
                if (uCharacterPositions[c].y < -50.0) continue;
                vec2 diff = wp.xz - uCharacterPositions[c].xz;
                float d = length(diff);
                if (d < 1.15 && d > 0.001) {
                    float push = (1.15 - d) / 1.15 * 0.45 * bend;
                    wp.xz += (diff / d) * push;
                    wp.y *= (1.0 - 0.35 * push);
                }
            }

            vHeightFrac = aBladeHeightFrac;
            vWorldPos = wp;
            gl_Position = uViewProj * vec4(wp, 1.0);
        }
    """.trimIndent()

    val GRASS_FRAGMENT = """#version 300 es
        precision highp float;
        in float vHeightFrac;
        in vec3 vWorldPos;
        uniform vec3 uCameraPos;
        out vec4 fragColor;

        void main() {
            vec3 rootCol = vec3(0.025, 0.055, 0.035);
            vec3 tipCol = vec3(0.11, 0.22, 0.14);
            vec3 col = mix(rootCol, tipCol, vHeightFrac);
            float camDist = length(uCameraPos - vWorldPos);
            float fog = clamp(1.0 - exp(-camDist * 0.0185), 0.0, 0.90);
            col = mix(col, vec3(0.045, 0.065, 0.11), fog);
            fragColor = vec4(pow(col, vec3(1.0 / 2.2)), 1.0);
        }
    """.trimIndent()

    val BEAM_VERTEX = """#version 300 es
        precision highp float;
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aTexCoord;

        uniform mat4 uModel;
        uniform mat4 uViewProj;

        out vec3 vWorldPos;
        out vec3 vNormal;
        out vec2 vTexCoord;

        void main() {
            vec4 wp = uModel * vec4(aPosition, 1.0);
            vWorldPos = wp.xyz;
            vNormal = normalize(mat3(uModel) * aNormal);
            vTexCoord = aTexCoord;
            gl_Position = uViewProj * wp;
        }
    """.trimIndent()

    val BEAM_FRAGMENT = """#version 300 es
        precision highp float;
        in vec3 vWorldPos;
        in vec3 vNormal;
        in vec2 vTexCoord;

        uniform vec3 uCameraPos;
        uniform float uTime;

        out vec4 fragColor;

        void main() {
            vec3 V = normalize(uCameraPos - vWorldPos);
            float edgeFade = pow(abs(dot(normalize(vNormal), V)), 1.6);
            float heightFade = smoothstep(0.0, 0.25, vTexCoord.y) * smoothstep(1.0, 0.35, vTexCoord.y);
            float mistBand = 0.78 + 0.22 * sin(vTexCoord.y * 12.0 - uTime * 0.9 + vTexCoord.x * 6.28);
            float alpha = edgeFade * heightFade * mistBand * 0.085;
            vec3 beamCol = vec3(0.62, 0.76, 1.0);
            fragColor = vec4(beamCol * alpha, alpha);
        }
    """.trimIndent()

    val PARTICLE_VERTEX = """#version 300 es
        precision highp float;
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in float aSize;
        layout(location = 2) in vec4 aColor;

        uniform mat4 uViewProj;
        uniform float uScreenScale;

        out vec4 vColor;

        void main() {
            vec4 clip = uViewProj * vec4(aPosition, 1.0);
            gl_Position = clip;
            gl_PointSize = clamp((aSize * uScreenScale) / max(clip.w, 0.5), 1.5, 44.0);
            vColor = aColor;
        }
    """.trimIndent()

    val PARTICLE_FRAGMENT = """#version 300 es
        precision highp float;
        in vec4 vColor;
        out vec4 fragColor;

        void main() {
            vec2 c = gl_PointCoord * 2.0 - 1.0;
            float r2 = dot(c, c);
            if (r2 > 1.0) discard;
            float soft = exp(-r2 * 2.8);
            fragColor = vec4(vColor.rgb * soft, vColor.a * soft);
        }
    """.trimIndent()

    val TRAIL_VERTEX = """#version 300 es
        precision highp float;
        layout(location = 0) in vec3 aPosition;
        layout(location = 1) in vec4 aColor;

        uniform mat4 uViewProj;
        out vec4 vColor;

        void main() {
            gl_Position = uViewProj * vec4(aPosition, 1.0);
            vColor = aColor;
        }
    """.trimIndent()

    val TRAIL_FRAGMENT = """#version 300 es
        precision highp float;
        in vec4 vColor;
        out vec4 fragColor;

        void main() {
            fragColor = vColor;
        }
    """.trimIndent()
}
