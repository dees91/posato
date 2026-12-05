import { Composition, Still } from "remotion";
import { PlayFeatureGraphic } from "./PlayFeatureGraphic";
import { SocialPreview } from "./SocialPreview";
import { StepStill } from "./StepStill";
import { Hero } from "./Hero";
import { Walkthrough } from "./Story";
import { HERO, PLAY_FEATURE_GRAPHIC, SOCIAL_PREVIEW, STILLS, totalFrames, VIDEO, WALKTHROUGH } from "./storyboard";

export const RemotionRoot = () => (
  <>
    <Composition id="Hero" component={Hero} durationInFrames={HERO.frames} fps={VIDEO.fps} width={VIDEO.width} height={VIDEO.height} />
    <Composition
      id="Walkthrough"
      component={Walkthrough}
      durationInFrames={totalFrames(WALKTHROUGH)}
      fps={VIDEO.fps}
      width={VIDEO.width}
      height={VIDEO.height}
    />
    <Still id="StepWebsites" component={StepStill} width={1920} height={1080} defaultProps={STILLS.StepWebsites} />
    <Still id="StepDuration" component={StepStill} width={1920} height={1080} defaultProps={STILLS.StepDuration} />
    <Still id="StepSchedules" component={StepStill} width={1920} height={1080} defaultProps={STILLS.StepSchedules} />
    <Still id="StepFolder" component={StepStill} width={1920} height={1080} defaultProps={STILLS.StepFolder} />
    <Still id="StepIcloud" component={StepStill} width={1920} height={1080} defaultProps={STILLS.StepIcloud} />
    <Still id="StepExport" component={StepStill} width={1920} height={1080} defaultProps={STILLS.StepExport} />
    <Still id="StepBreak" component={StepStill} width={1920} height={1080} defaultProps={STILLS.StepBreak} />
    <Still id="StepHistory" component={StepStill} width={1920} height={1080} defaultProps={STILLS.StepHistory} />
    <Still id="SocialPreview" component={SocialPreview} width={SOCIAL_PREVIEW.width} height={SOCIAL_PREVIEW.height} />
    <Still id="PlayFeatureGraphic" component={PlayFeatureGraphic} width={PLAY_FEATURE_GRAPHIC.width} height={PLAY_FEATURE_GRAPHIC.height} />
  </>
);
