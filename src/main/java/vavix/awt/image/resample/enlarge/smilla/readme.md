# vavix.awt.image.resample.enlarge.smilla

an image enlarger library, java port of SmillaEnlarger 0.9.0

## Usage

```java
BufferedImage dst = new SmillaEnlarger().enlarge(src, 4);                      // "default" preset
BufferedImage dst = new SmillaEnlarger(SmillaEnlarger.SHARP).enlarge(src, 4);
BufferedImage dst = new SmillaEnlarger(new EnlargeParamInt(sharp, flat, dither, deNoise, preSharp, fractNoise)).enlarge(src, 4);
```

* rgb and argb (alpha) images are supported
* scale factors less than 1 shrink the image

## References

- [Smilla Enlarger](http://sourceforge.net/projects/imageenlarger/)
