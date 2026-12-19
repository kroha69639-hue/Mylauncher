package com.strikezone.app;

/** GLSL ES 3.00. Чистая Java: те же строки гоняются в WebGL2-стенде на компьютере. */
final class Shaders {
    static final String NOISE =
        "uniform sampler2D uNz;\n"
      + "float hash(vec3 p){ p=fract(p*0.3183099+0.1); p*=17.0; return fract(p.x*p.y*p.z*(p.x+p.y+p.z)); }\n"
      + "float vnoise(vec3 x){ vec3 i=floor(x); vec3 f=fract(x); f=f*f*(3.0-2.0*f); vec2 uv=i.xy+vec2(37.0,17.0)*i.z+f.xy; vec2 rg=textureLod(uNz,(uv+0.5)*0.00390625,0.0).xy; return mix(rg.x,rg.y,f.z); }\n"
      + "float fbm(vec3 p){ return vnoise(p)*0.55+vnoise(p*2.13)*0.3+vnoise(p*4.37)*0.15; }\n"
      + "vec3 lin(vec3 c){ return pow(c,vec3(2.2)); }\n"
      + "vec3 tone(vec3 c){ c=(c*(2.51*c+0.03))/(c*(2.43*c+0.59)+0.14); return pow(clamp(c,0.0,1.0),vec3(1.0/2.2)); }\n";

    static final String WORLD_VS =
        "#version 300 es\nlayout(location=0) in vec3 aP; layout(location=1) in vec3 aN; layout(location=2) in vec4 aC;\n"
      + "uniform mat4 uVP; uniform mat4 uLVP; uniform mat4 uModel; out vec3 vN; out vec4 vC; out vec3 vW; out vec4 vL; out vec3 vP;\n"
      + "void main(){ vP=aP; vec4 w=uModel*vec4(aP,1.0); vN=mat3(uModel)*aN; vC=aC; vW=w.xyz; vL=uLVP*w; gl_Position=uVP*w; }";

    static final String WORLD_FS =
        "#version 300 es\nprecision highp float; precision highp sampler2DShadow;\n"
      + "in vec3 vN; in vec4 vC; in vec3 vW; in vec4 vL; in vec3 vP;\n"
      + "uniform vec3 uSun; uniform vec3 uSunCol; uniform vec3 uCam; uniform vec3 uFog; uniform vec3 uSkyTop; uniform vec3 uGround;\n"
      + "uniform float uFogK; uniform float uAmb; uniform int uMode; uniform int uQ; uniform vec3 uTeam; uniform float uShadow; uniform float uTexel; uniform sampler2DShadow uSh;\n"
      + "out vec4 o;\n" + NOISE
      + "vec2 planar(vec3 p, vec3 n){ vec3 a=abs(n); if(a.y>0.6) return p.xz; if(a.x>a.z) return vec2(p.z,p.y); return vec2(p.x,p.y); }\n"
      + "void surf(int k, vec3 p, vec3 n, inout vec3 alb, out float h, out float spec, out float shin){\n"
      + " vec2 uv=planar(p,n); float g=fbm(p*1.7); float fine=vnoise(p*14.0); h=fine*0.004; spec=0.05; shin=14.0;\n"
      + " float ao=mix(0.62,1.0,smoothstep(0.0,0.55,p.y));\n"
      + " if(k==0){ vec2 q=abs(fract(uv)-0.5); float seam=smoothstep(0.46,0.497,max(q.x,q.y));\n"
      + "   float cr=smoothstep(0.014,0.0,abs(vnoise(vec3(p.x*1.7,0.0,p.z*1.7))-0.5))*step(0.58,vnoise(vec3(p.x*0.45+9.0,0.0,p.z*0.45))); float tile=hash(vec3(floor(uv),2.0));\n"
      + "   alb*=(0.78+0.34*g)*(0.93+0.14*tile)*(1.0-0.38*seam)*(1.0-0.4*cr); h=fine*0.007-seam*0.014-cr*0.01+g*0.012; }\n"
      + " else if(k==3){ alb*=(0.8+0.32*g)*ao; h=fine*0.006+g*0.012; }\n"
      + " else if(k==4){ float s=smoothstep(0.482,0.5,abs(fract(uv.x*0.5)-0.5)); float hole=smoothstep(0.74,0.8,vnoise(p*11.0));\n"
      + "   alb*=(0.78+0.36*g)*(1.0-0.4*s)*(1.0-0.18*hole)*ao; h=fine*0.007-s*0.012-hole*0.004+g*0.01; }\n"
      + " else if(k==6){ float v=uv.y/0.085; float row=floor(v); float u=uv.x/0.26+0.5*mod(row,2.0); vec2 f=fract(vec2(u,v));\n"
      + "   float br=smoothstep(0.0,0.07,f.x)*smoothstep(1.0,0.93,f.x)*smoothstep(0.0,0.12,f.y)*smoothstep(1.0,0.88,f.y);\n"
      + "   float hv=hash(vec3(floor(u),row,1.0)); vec3 bc=alb*(0.7+0.55*hv)*(0.85+0.3*g);\n"
      + "   alb=mix(vec3(0.32,0.31,0.29),bc,br)*ao; h=br*0.011+fine*0.005; shin=10.0; }\n"
      + " else if(k==9){ float rib=sin(uv.x*22.0); float rust=smoothstep(0.5,0.78,fbm(vec3(p.x*2.0,p.y*0.8,p.z*2.0)+7.0));\n"
      + "   float streak=vnoise(vec3(p.x*9.0,p.y*0.5,p.z*9.0));\n"
      + "   alb=mix(alb*(0.82+0.18*rib)*(0.85+0.3*streak),vec3(0.34,0.13,0.05),rust*0.75)*ao;\n"
      + "   h=rib*0.013+fine*0.002; spec=mix(0.6,0.06,rust); shin=44.0; }\n"
      + " else if(k==12){ float pl=floor(uv.y/0.2); float pf=fract(uv.y/0.2);\n"
      + "   float gr=n.y>0.6?fbm(vec3(uv.x*5.0,uv.y*5.0,0.5)):fbm(vec3(uv.x*1.6,uv.y*26.0,pl*4.3)); float seam=smoothstep(0.07,0.0,pf)+smoothstep(0.93,1.0,pf);\n"
      + "   float nail=smoothstep(0.03,0.0,length(vec2(fract(uv.x*1.0)-0.5,pf-0.5)-vec2(0.38,0.0)));\n"
      + "   alb*=(0.68+0.62*gr)*(1.0-0.55*clamp(seam,0.0,1.0))*(0.88+0.24*hash(vec3(pl,3.0,1.0)))*ao;\n"
      + "   h=gr*0.009-seam*0.012; spec=0.12; shin=20.0; }\n"
      + " else if(k==15){ alb=vec3(0.012,0.022,0.035); h=0.0; spec=1.0; shin=140.0; }\n"
      + " else { alb*=ao; }\n"
      + "}\n"
      + "float shadowAt(vec3 sc){ if(sc.x<0.0||sc.x>1.0||sc.y<0.0||sc.y>1.0||sc.z>1.0) return 1.0; float t=uTexel; float s=0.0;\n"
      + " s+=texture(uSh,vec3(sc.xy+vec2(-0.75,-0.25)*t,sc.z)); s+=texture(uSh,vec3(sc.xy+vec2(0.25,-0.75)*t,sc.z));\n"
      + " s+=texture(uSh,vec3(sc.xy+vec2(0.75,0.25)*t,sc.z)); s+=texture(uSh,vec3(sc.xy+vec2(-0.25,0.75)*t,sc.z));\n"
      + " if(uQ>=3){ s+=texture(uSh,vec3(sc.xy+vec2(-1.6,0.9)*t,sc.z)); s+=texture(uSh,vec3(sc.xy+vec2(1.5,-1.0)*t,sc.z)); s+=texture(uSh,vec3(sc.xy+vec2(0.9,1.6)*t,sc.z)); s+=texture(uSh,vec3(sc.xy+vec2(-0.9,-1.6)*t,sc.z)); return s*0.125; }\n"
      + " return s*0.25; }\n"
      + "void main(){\n"
      + " vec3 n=normalize(vN); vec3 V=normalize(uCam-vW);\n"
      + " if(vC.a<0.6){ vec3 e=lin(vC.rgb)*2.2; float f=1.0-exp(-uFogK*length(vW-uCam)); e=mix(e,lin(uFog),clamp(f,0.0,1.0)); o=vec4(tone(e),1.0); return; }\n"
      + " vec3 alb=lin(vC.rgb); float spec=0.1, shin=16.0, h=0.0; int k=int(floor((1.0-vC.a)*100.0+0.5));\n"
      + " if(uMode==0){ if(uQ==0){ alb*=mix(0.62,1.0,smoothstep(0.0,0.55,vW.y))*(0.9+0.2*vnoise(vW*1.7)); if(k==15){ alb=vec3(0.012,0.022,0.035); spec=1.0; shin=140.0; } }\n"
      + "   else { surf(k,vW,n,alb,h,spec,shin);\n"
      + "   if(uQ>=2){ vec3 dpx=dFdx(vW), dpy=dFdy(vW); float dhx=dFdx(h), dhy=dFdy(h); vec3 r1=cross(dpy,n), r2=cross(n,dpx); float det=dot(dpx,r1);\n"
      + "   vec3 gr=sign(det)*(dhx*r1+dhy*r2); n=normalize(abs(det)*n-gr); } } }\n"
      + " else if(uMode==1){ spec=0.6; shin=60.0; if(k==26){ spec=0.2; shin=26.0; }\n"
      + "   if(k==27){ spec=0.05; shin=8.0; float wv=sin(vP.x*2300.0)*sin(vP.y*2300.0)+sin(vP.y*2300.0)*sin(vP.z*2300.0)+sin(vP.z*2300.0)*sin(vP.x*2300.0); alb*=0.88+0.07*wv; n=normalize(n+0.22*vec3(sin(vP.y*1900.0+vP.z*700.0),sin(vP.z*1900.0+vP.x*700.0),sin(vP.x*1900.0+vP.y*700.0))); }\n"
      + "   if(k==28){ spec=0.35; shin=36.0; float wv=sin(vP.x*900.0)*sin(vP.z*900.0); alb*=0.9+0.1*wv; } }\n"
      + " else { spec=0.12; shin=14.0; if(k==1){ alb*=lin(uTeam)*2.6; } }\n"
      + " vec3 L=normalize(uSun); float wrap=(uMode==1&&k==26)?0.4:((uMode==1&&k==27)?0.3:0.0); float ndl=max((dot(n,L)+wrap)/(1.0+wrap),0.0); float sh=1.0;\n"
      + " if(uShadow>0.5){ vec3 sc=vL.xyz/vL.w*0.5+0.5; sc.z-=0.0012+0.002*(1.0-ndl); sh=shadowAt(sc); }\n"
      + " vec3 sky=mix(lin(uGround),lin(uSkyTop),n.y*0.5+0.5);\n"
      + " vec3 H=normalize(L+V); float sp=pow(max(dot(n,H),0.0),shin)*spec*(shin*0.04+0.6);\n"
      + " vec3 col=alb*(sky*uAmb+lin(uSunCol)*ndl*sh*1.5)+lin(uSunCol)*sp*sh*ndl;\n"
      + " if(uMode==1){ vec3 R=reflect(-V,n); float fr=pow(1.0-max(dot(n,V),0.0),3.0); vec3 env=mix(lin(uGround),lin(uSkyTop),clamp(R.y*0.5+0.5,0.0,1.0));\n"
      + "   col+=env*(0.08+0.35*fr)*spec*(0.3+alb.r+alb.g+alb.b)*0.5; col+=alb*fr*0.15; }\n"
      + " if(uMode==1&&k==26){ col+=alb*vec3(0.9,0.25,0.1)*pow(1.0-max(dot(n,L),0.0),3.0)*0.12*uAmb; }\n"
      + " if(uMode==2){ col+=alb*pow(1.0-max(dot(n,V),0.0),3.0)*0.12; }\n"
      + " else if(k==15){ vec3 R=reflect(-V,n); col+=mix(lin(uGround),lin(uSkyTop),clamp(R.y*0.5+0.5,0.0,1.0))*0.35; }\n"
      + " if(uQ>=2&&uMode==0){ col+=alb*lin(uGround)*clamp(-n.y*0.5+0.25,0.0,0.5)*0.5*uAmb; }\n"
      + " float fd=length(vW-uCam); float f=1.0-exp(-uFogK*fd); vec3 fc=lin(uFog); if(uQ>=2){ fc+=lin(uSunCol)*pow(max(dot(-V,L),0.0),8.0)*0.35*clamp(f,0.0,1.0); } col=mix(col,fc,clamp(f,0.0,1.0));\n"
      + " o=vec4(tone(col),1.0); }";

    static final String SHADOW_VS = "#version 300 es\nlayout(location=0) in vec3 aP; uniform mat4 uLVP; uniform mat4 uModel; void main(){ gl_Position=uLVP*uModel*vec4(aP,1.0); }";
    static final String SHADOW_FS = "#version 300 es\nprecision mediump float; out vec4 o; void main(){ o=vec4(0.0); }";

    static final String SKY_VS =
        "#version 300 es\nout vec2 vP; void main(){ vec2 p=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2)); vP=p*2.0-1.0; gl_Position=vec4(vP,0.0,1.0); }";
    static final String SKY_FS =
        "#version 300 es\nprecision highp float; in vec2 vP; uniform vec3 uF; uniform vec3 uR; uniform vec3 uU; uniform vec2 uTan;\n"
      + "uniform vec3 uSun; uniform vec3 uTop; uniform vec3 uBot; uniform vec3 uFog; uniform float uTime; uniform vec3 uSunCol; out vec4 o;\n" + NOISE
      + "void main(){ vec3 d=normalize(uF+uR*vP.x*uTan.x+uU*vP.y*uTan.y); vec3 L=normalize(uSun);\n"
      + " float t=clamp(d.y,0.0,1.0); vec3 col=mix(lin(uBot),lin(uTop),pow(t,0.55));\n"
      + " float sd=max(dot(d,L),0.0); col+=lin(uSunCol)*(pow(sd,900.0)*6.0+pow(sd,24.0)*0.28+pow(sd,5.0)*0.08);\n"
      + " if(d.y>0.0){ vec2 uv=d.xz/(d.y+0.28)*2.2+vec2(uTime*0.01,0.0); float c=fbm(vec3(uv,1.3)); c=smoothstep(0.5,0.85,c);\n"
      + "   float lit=0.75+0.35*pow(sd,3.0); col=mix(col,lin(vec3(0.95,0.96,0.98))*lit*0.9,c*0.75*smoothstep(0.0,0.25,d.y)); }\n"
      + " col=mix(col,lin(uFog),smoothstep(0.12,-0.02,d.y)); o=vec4(tone(col),1.0); }";
}
