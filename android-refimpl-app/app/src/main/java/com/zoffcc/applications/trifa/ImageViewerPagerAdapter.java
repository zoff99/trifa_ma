package com.zoffcc.applications.trifa;

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy;
import com.bumptech.glide.request.RequestOptions;

import java.util.List;

/**
 * The pages of the image and video viewer: one page for each image or video
 * of a chat, in a row that is swiped left and right.
 */
public class ImageViewerPagerAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder>
{
    /** The two kinds of pages. */
    private static final int PAGE_IMAGE = 0;
    private static final int PAGE_VIDEO = 1;

    /** Tells the viewer screen when a video page comes on screen or leaves it. */
    interface VideoPageListener
    {
        /** A video page was put on screen (it may still be sliding in). */
        void on_video_page_attached(int position);

        /** A video page was taken off screen. */
        void on_video_page_detached(ChatVideoPlayback.Page page);
    }

    private VideoPageListener video_page_listener = null;

    private List<Message_for_img> imageMessages;
    private ImageviewerActivity activity;

    // --- CONFIGURABLE RESOLUTION LIMIT ---
    // Change this value to increase/decrease zoom sharpness and memory usage.
    // 2048 uses ~16MB RAM per image. 4096 uses ~64MB RAM.
    private static final int MAX_IMAGE_RESOLUTION_PX = 2048;

    public ImageViewerPagerAdapter(ImageviewerActivity activity, List<Message_for_img> imageMessages)
    {
        this.activity = activity;
        this.imageMessages = imageMessages;
    }

    void set_video_page_listener(final VideoPageListener listener)
    {
        video_page_listener = listener;
    }

    @Override
    public int getItemViewType(int position)
    {
        try
        {
            final Message_for_img msg = imageMessages.get(position);
            if ((msg != null) && msg.is_video)
            {
                return PAGE_VIDEO;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return PAGE_IMAGE;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType)
    {
        if (viewType == PAGE_VIDEO)
        {
            View video_view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_imageviewer_video_page,
                                                                               parent, false);
            return new VideoViewHolder(video_view);
        }
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_imageviewer_page, parent, false);
        return new ImageViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position)
    {
        Message_for_img msg = imageMessages.get(position);
        if (holder instanceof VideoViewHolder)
        {
            ((VideoViewHolder) holder).bind(msg);
        }
        else if (holder instanceof ImageViewHolder)
        {
            ((ImageViewHolder) holder).bind(msg, activity);
        }
    }

    @Override
    public void onViewAttachedToWindow(@NonNull RecyclerView.ViewHolder holder)
    {
        super.onViewAttachedToWindow(holder);
        try
        {
            if ((holder instanceof VideoViewHolder) && (video_page_listener != null))
            {
                video_page_listener.on_video_page_attached(holder.getAdapterPosition());
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    public void onViewRecycled(@NonNull RecyclerView.ViewHolder holder)
    {
        super.onViewRecycled(holder);
        if (!(holder instanceof ImageViewHolder))
        {
            return;
        }
        // Reset transformations immediately when the view is fully swiped away and recycled
        if (((ImageViewHolder) holder).photoView != null)
        {
            ((ImageViewHolder) holder).photoView.resetState();
        }
    }

    @Override
    public void onViewDetachedFromWindow(@NonNull RecyclerView.ViewHolder holder)
    {
        super.onViewDetachedFromWindow(holder);
        if (holder instanceof VideoViewHolder)
        {
            // a video page that leaves the screen must stop playing
            try
            {
                if (video_page_listener != null)
                {
                    video_page_listener.on_video_page_detached(((VideoViewHolder) holder).page);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            return;
        }
        if (!(holder instanceof ImageViewHolder))
        {
            return;
        }
        // Reset when the view is fully swiped away and detached
        if (((ImageViewHolder) holder).photoView != null)
        {
            ((ImageViewHolder) holder).photoView.resetState();
        }
    }

    /**
     * One video page. It only shows the start look of the video here (the
     * small preview picture, the play button and the VFS badge). Playing is
     * done by ChatVideoPlayback, when the page is the one on screen.
     */
    static class VideoViewHolder extends RecyclerView.ViewHolder
    {
        final ChatVideoPlayback.Page page;
        final TextView vfsIndicator;

        VideoViewHolder(@NonNull View itemView)
        {
            super(itemView);
            page = new ChatVideoPlayback.Page(itemView);
            vfsIndicator = itemView.findViewById(R.id.vfs_indicator);
        }

        void bind(final Message_for_img msg)
        {
            try
            {
                if (page.center_play != null)
                {
                    page.center_play.setVisibility(View.VISIBLE);
                }

                // The Media tab has made a small picture of most videos already. It is
                // shown until the player draws the real first picture. No new picture
                // is made here.
                if (page.poster != null)
                {
                    android.graphics.Bitmap preview = null;
                    if ((msg != null) && (msg.filename_fullpath != null))
                    {
                        preview = ChatVideoThumbnailer.cached(msg.filename_fullpath);
                    }
                    page.poster.setImageBitmap(preview);
                    page.poster.setVisibility((preview != null) ? View.VISIBLE : View.GONE);
                }

                if (vfsIndicator != null)
                {
                    final boolean received = (msg != null) &&
                                             (msg.direction != TRIFAGlobals.TRIFA_FT_DIRECTION.TRIFA_FT_DIRECTION_OUTGOING.value);
                    vfsIndicator.setVisibility(received ? View.VISIBLE : View.GONE);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }

    @Override
    public int getItemCount()
    {
        return imageMessages != null ? imageMessages.size() : 0;
    }

    static class ImageViewHolder extends RecyclerView.ViewHolder
    {
        GestureImageView photoView;
        TextView vfsIndicator;

        public ImageViewHolder(@NonNull View itemView)
        {
            super(itemView);
            photoView = itemView.findViewById(R.id.photo_view);
            vfsIndicator = itemView.findViewById(R.id.vfs_indicator);
        }

        void bind(Message_for_img msg, ImageviewerActivity activity)
        {
            // Reset any previous zoom/pan/rotation when this ViewHolder is bound
            photoView.resetState();

            if (msg == null || msg.filename_fullpath == null)
            {
                photoView.setImageResource(R.drawable.round_loading_animation);
                if (vfsIndicator != null)
                {
                    vfsIndicator.setVisibility(View.GONE);
                }
                return;
            }

            photoView.setImageResource(R.drawable.round_loading_animation);

            load_image_with_glide(msg, activity);

            if (vfsIndicator != null)
            {
                if (msg.direction != TRIFAGlobals.TRIFA_FT_DIRECTION.TRIFA_FT_DIRECTION_OUTGOING.value)
                {
                    vfsIndicator.setVisibility(View.VISIBLE);
                }
                else
                {
                    vfsIndicator.setVisibility(View.GONE);
                }
            }
        }

        /** Part of bind(): loads the image, limited in size to avoid running out of memory. */
        private void load_image_with_glide(final Message_for_img msg, final ImageviewerActivity activity)
        {
            try
            {
                try
                {
                    // Compromise: Load up to the configured limit for crisp zooming, but cap memory to prevent OOMs
                    RequestOptions req_options = new RequestOptions()
                            .override(MAX_IMAGE_RESOLUTION_PX, MAX_IMAGE_RESOLUTION_PX)
                            .downsample(DownsampleStrategy.CENTER_INSIDE);
                    String path = msg.filename_fullpath;
                    String uriStr = msg.getfile_uri();
                    if (uriStr == null || uriStr.isEmpty())
                    {
                        uriStr = path;
                    }

                    boolean is_uri = uriStr.startsWith("content://") || uriStr.startsWith("file://");

                    if (msg.direction == TRIFAGlobals.TRIFA_FT_DIRECTION.TRIFA_FT_DIRECTION_OUTGOING.value)
                    {
                        if (is_uri)
                        {
                            GlideApp.with(activity)
                                    .load(Uri.parse(uriStr))
                                    .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
                                    .skipMemoryCache(false)
                                    .apply(req_options)
                                    .placeholder(R.drawable.round_loading_animation)
                                    .error(R.drawable.round_loading_animation)
                                    .into(photoView);
                        }
                        else
                        {
                            GlideApp.with(activity)
                                    .load(new java.io.File(path))
                                    .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
                                    .skipMemoryCache(false)
                                    .apply(req_options)
                                    .placeholder(R.drawable.round_loading_animation)
                                    .error(R.drawable.round_loading_animation)
                                    .into(photoView);
                        }
                    }
                    else
                    {
                        if (is_uri)
                        {
                            GlideApp.with(activity)
                                    .load(Uri.parse(uriStr))
                                    .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
                                    .skipMemoryCache(false)
                                    .apply(req_options)
                                    .placeholder(R.drawable.round_loading_animation)
                                    .error(R.drawable.round_loading_animation)
                                    .into(photoView);
                        }
                        else
                        {
                            GlideApp.with(activity)
                                    .load(new info.guardianproject.iocipher.File(path))
                                    .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
                                    .skipMemoryCache(false)
                                    .apply(req_options)
                                    .placeholder(R.drawable.round_loading_animation)
                                    .error(R.drawable.round_loading_animation)
                                    .into(photoView);
                        }
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }
}
